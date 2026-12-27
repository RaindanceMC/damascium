package de.raindancer118.damascium.vulkan;

import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.backend.vulkan.VulkanConst;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.mojang.renderpearl.backend.vulkan.VulkanGpuBuffer;
import com.mojang.renderpearl.backend.vulkan.VulkanUtils;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkBindSparseInfo;
import org.lwjgl.vulkan.VkBufferCreateInfo;
import org.lwjgl.vulkan.VkMemoryAllocateInfo;
import org.lwjgl.vulkan.VkMemoryRequirements;
import org.lwjgl.vulkan.VkPhysicalDeviceMemoryProperties;
import org.lwjgl.vulkan.VkQueueFamilyProperties;
import org.lwjgl.vulkan.VkSemaphoreCreateInfo;
import org.lwjgl.vulkan.VkSemaphoreTypeCreateInfo;
import org.lwjgl.vulkan.VkSparseBufferMemoryBindInfo;
import org.lwjgl.vulkan.VkSparseMemoryBind;
import org.lwjgl.vulkan.VkTimelineSemaphoreSubmitInfo;

/**
 * A buffer with addresses for all it may ever need, which gets memory for them piece by piece. Growing neither copies anything nor needs
 * the memory twice, and what lies at the end can go back. See docs/PROOF.md, lemma 45.
 */
final class PagedBuffer extends VulkanGpuBuffer implements ComputeDevice.Paged {
	/** In bytes. Some drivers stop after 4096 pieces of memory for the whole game, but only whole pieces can go back. */
	private static final long LEAST = 1 << 20;
	private static final long MOST = 1 << 24;

	private record Piece(long memory, long start, long length) {
		long end() {
			return start + length;
		}
	}

	private final VulkanDevice device;
	/** With the last page full. */
	private final long whole;
	private final long page;
	private final int memoryType;
	/** One behind the other without a gap. */
	private final Deque<Piece> pieces = new ArrayDeque<>();
	/** Counts how often pieces came or went, so that later commands can wait for it. */
	private final long changes;
	private long change;
	private int shrinks;
	private boolean isClosed;

	PagedBuffer(VulkanDevice device, String name, long size, int usage) {
		super(create(device, size, usage), usage, size);
		this.device = device;
		device.instance().debug().setObjectName(device.vkDevice(), VK12.VK_OBJECT_TYPE_BUFFER, vkBuffer(), name);
		try (var stack = MemoryStack.stackPush()) {
			var wanted = VkMemoryRequirements.malloc(stack);
			VK12.vkGetBufferMemoryRequirements(device.vkDevice(), vkBuffer(), wanted);
			whole = wanted.size();
			page = wanted.alignment();
			memoryType = memoryType(wanted.memoryTypeBits(), stack);
			var kind = VkSemaphoreTypeCreateInfo.calloc(stack).sType$Default().semaphoreType(VK12.VK_SEMAPHORE_TYPE_TIMELINE);
			var handle = stack.mallocLong(1);
			check(VK12.vkCreateSemaphore(device.vkDevice(), VkSemaphoreCreateInfo.calloc(stack).sType$Default().pNext(kind), null, handle));
			changes = handle.get(0);
		}
	}

	/** Whether the queue that draws can also give memory to buffers. */
	static boolean canBind(VulkanDevice device) {
		try (var stack = MemoryStack.stackPush()) {
			var card = device.vkDevice().getPhysicalDevice();
			var count = stack.mallocInt(1);
			VK12.vkGetPhysicalDeviceQueueFamilyProperties(card, count, null);
			var families = VkQueueFamilyProperties.malloc(count.get(0), stack);
			VK12.vkGetPhysicalDeviceQueueFamilyProperties(card, count, families);
			return (families.get(device.graphicsQueue().queueFamilyIndex()).queueFlags() & VK12.VK_QUEUE_SPARSE_BINDING_BIT) != 0;
		}
	}

	private static long create(VulkanDevice device, long size, int usage) {
		try (var stack = MemoryStack.stackPush()) {
			var handle = stack.mallocLong(1);
			var info = VkBufferCreateInfo.calloc(stack).sType$Default().size(size).usage(VulkanConst.bufferUsageToVk(usage))
					.flags(VK12.VK_BUFFER_CREATE_SPARSE_BINDING_BIT | VK12.VK_BUFFER_CREATE_SPARSE_RESIDENCY_BIT);
			VulkanUtils.crashIfFailure(device, VK12.vkCreateBuffer(device.vkDevice(), info, null, handle), "Cannot reserve addresses");
			return handle.get(0);
		}
	}

	private void check(int result) {
		VulkanUtils.crashIfFailure(device, result, "Cannot give memory to a buffer");
	}

	/** @return the first one on the graphics card itself. Drivers sort them by how fast they are */
	private int memoryType(int allowed, MemoryStack stack) {
		var all = VkPhysicalDeviceMemoryProperties.malloc(stack);
		VK12.vkGetPhysicalDeviceMemoryProperties(device.vkDevice().getPhysicalDevice(), all);
		for (int type = 0; type < all.memoryTypeCount(); type++) {
			if ((allowed >> type & 1) != 0
					&& (all.memoryTypes(type).propertyFlags() & VK12.VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT) != 0) {
				return type;
			}
		}
		return Integer.numberOfTrailingZeros(allowed);
	}

	/** Up to here there is memory. */
	@Override
	public long filled() {
		return pieces.isEmpty() ? 0 : pieces.getLast().end();
	}

	/**
	 * Gets memory for that many bytes. Commands from now on can use it.
	 *
	 * @return false if there is none left
	 */
	@Override
	public boolean reach(long bytes) {
		// Whatever was about to go stays
		shrinks++;
		var added = new ArrayList<Piece>();
		boolean isEnough = true;
		while (isEnough && filled() < bytes) {
			long start = filled();
			long length = Math.min((Math.clamp(bytes - start, LEAST, MOST) + page - 1) / page * page, whole - start);
			long memory = allocate(length);
			isEnough = memory != VK12.VK_NULL_HANDLE;
			if (isEnough) {
				added.add(new Piece(memory, start, length));
				pieces.add(added.getLast());
			}
		}
		bind(added);
		return isEnough;
	}

	/** @return nothing if there is none left */
	private long allocate(long length) {
		try (var stack = MemoryStack.stackPush()) {
			var handle = stack.mallocLong(1);
			var info = VkMemoryAllocateInfo.calloc(stack).sType$Default().allocationSize(length).memoryTypeIndex(memoryType);
			int result = VK12.vkAllocateMemory(device.vkDevice(), info, null, handle);
			if (result == VK12.VK_ERROR_OUT_OF_DEVICE_MEMORY || result == VK12.VK_ERROR_OUT_OF_HOST_MEMORY
					|| result == VK12.VK_ERROR_TOO_MANY_OBJECTS) {
				return VK12.VK_NULL_HANDLE;
			}
			check(result);
			return handle.get(0);
		}
	}

	/**
	 * Gives back the memory behind that, as far as whole pieces go. Commands so far still find it, those from now on may not ask for it.
	 */
	@Override
	public void shrink(long bytes) {
		int mine = ++shrinks;
		if (!pieces.isEmpty() && pieces.getLast().start >= bytes) {
			device.createCommandEncoder().queueForDestroy(() -> {
				if (shrinks == mine && !isClosed) {
					free(bytes);
				}
			});
		}
	}

	private void free(long bytes) {
		var freed = new ArrayList<Piece>();
		var holes = new ArrayList<Piece>();
		while (!pieces.isEmpty() && pieces.getLast().start >= bytes) {
			var piece = pieces.removeLast();
			freed.add(piece);
			holes.add(new Piece(VK12.VK_NULL_HANDLE, piece.start, piece.length));
		}
		bind(holes);
		device.createCommandEncoder().queueForDestroy(() -> free(freed));
	}

	private void free(Iterable<Piece> freed) {
		freed.forEach(piece -> VK12.vkFreeMemory(device.vkDevice(), piece.memory, null));
	}

	private void bind(List<Piece> changed) {
		if (changed.isEmpty()) {
			return;
		}
		try (var stack = MemoryStack.stackPush(); var binds = VkSparseMemoryBind.calloc(changed.size())) {
			for (int i = 0; i < changed.size(); i++) {
				var piece = changed.get(i);
				binds.get(i).resourceOffset(piece.start).size(piece.length).memory(piece.memory);
			}
			var buffer = VkSparseBufferMemoryBindInfo.calloc(1, stack).buffer(vkBuffer()).pBinds(binds);
			// Without waiting for the last change the card may end them in any order, and a page would go to the wrong memory
			var last = stack.longs(change);
			var values = VkTimelineSemaphoreSubmitInfo.calloc(stack).sType$Default().pWaitSemaphoreValues(last)
					.pSignalSemaphoreValues(stack.longs(++change));
			var info = VkBindSparseInfo.calloc(stack).sType$Default().pNext(values).pWaitSemaphores(stack.longs(changes))
					.pBufferBinds(buffer).pSignalSemaphores(stack.longs(changes));
			check(VK12.vkQueueBindSparse(device.graphicsQueue().vkQueue(), info, VK12.VK_NULL_HANDLE));
		}
		device.createCommandEncoder().waitSemaphore(changes, change, VK12.VK_PIPELINE_STAGE_ALL_COMMANDS_BIT);
	}

	@Override
	public GpuBufferSlice.MappedView map(long offset, long length, boolean read, boolean write) {
		throw new UnsupportedOperationException("Only the graphics card can see this one");
	}

	@Override
	public boolean isClosed() {
		return isClosed;
	}

	@Override
	public void close() {
		if (!isClosed) {
			isClosed = true;
			device.createCommandEncoder().queueForDestroy(this);
		}
	}

	@Override
	public void destroy() {
		VK12.vkDestroyBuffer(device.vkDevice(), vkBuffer(), null);
		VK12.vkDestroySemaphore(device.vkDevice(), changes, null);
		free(pieces);
	}
}
