package de.raindancer118.damascium.vulkan;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.mojang.renderpearl.frontend.FrontendGpuDevice;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.EXTMemoryBudget;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkExtensionProperties;
import org.lwjgl.vulkan.VkPhysicalDevice;
import org.lwjgl.vulkan.VkPhysicalDeviceFeatures;
import org.lwjgl.vulkan.VkPhysicalDeviceMemoryBudgetPropertiesEXT;
import org.lwjgl.vulkan.VkPhysicalDeviceMemoryProperties2;
import org.lwjgl.vulkan.VkPhysicalDeviceProperties;

/** The one with Vulkan. */
final class VulkanCard extends ComputeDevice {
	private static VulkanCard last;

	private final VulkanDevice device;
	private final int subpixelBits;
	private final long largestStorage;
	private final int texels;
	private final int draws;
	private final boolean startsAnywhere;
	private final boolean tellsMemory;
	private final boolean pages;

	private VulkanCard(VulkanDevice device) {
		this.device = device;
		try (var stack = MemoryStack.stackPush()) {
			var properties = VkPhysicalDeviceProperties.malloc(stack);
			VK12.vkGetPhysicalDeviceProperties(device.vkDevice().getPhysicalDevice(), properties);
			subpixelBits = properties.limits().subPixelPrecisionBits();
			largestStorage = Integer.toUnsignedLong(properties.limits().maxStorageBufferRange());
			texels = (int) Math.min(Integer.toUnsignedLong(properties.limits().maxTexelBufferElements()), Integer.MAX_VALUE);
			draws = (int) Math.min(Integer.toUnsignedLong(properties.limits().maxDrawIndirectCount()), Integer.MAX_VALUE);
			var features = VkPhysicalDeviceFeatures.malloc(stack);
			VK12.vkGetPhysicalDeviceFeatures(device.vkDevice().getPhysicalDevice(), features);
			startsAnywhere = features.drawIndirectFirstInstance();
			pages = Paging.isOn(device) && PagedBuffer.canBind(device);
			tellsMemory = hasExtension(device.vkDevice().getPhysicalDevice(), EXTMemoryBudget.VK_EXT_MEMORY_BUDGET_EXTENSION_NAME);
		}
	}

	private static boolean hasExtension(VkPhysicalDevice card, String name) {
		int[] count = new int[1];
		VK12.vkEnumerateDeviceExtensionProperties(card, (String) null, count, null);
		try (var all = VkExtensionProperties.malloc(count[0])) {
			VK12.vkEnumerateDeviceExtensionProperties(card, (String) null, count, all);
			return all.stream().anyMatch(extension -> extension.extensionNameString().equals(name));
		}
	}

	/** @return null with anything else, see {@link ComputeDevice#of} */
	static VulkanCard open(GpuDevice device) {
		if (!(device instanceof FrontendGpuDevice frontend && frontend.backend instanceof VulkanDevice vulkan)) {
			return null;
		}
		if (last == null || last.device != vulkan) {
			last = new VulkanCard(vulkan);
		}
		return last;
	}

	@Override
	public int subpixelBits() {
		return subpixelBits;
	}

	@Override
	public long largestStorage() {
		return largestStorage;
	}

	@Override
	public int texels() {
		return texels;
	}

	@Override
	public int draws() {
		return draws;
	}

	@Override
	public boolean startsAnywhere() {
		return startsAnywhere;
	}

	/** If the driver does not tell, there is room for everything. */
	@Override
	public Memory memory() {
		if (!tellsMemory) {
			return new Memory(0, Long.MAX_VALUE);
		}
		try (var stack = MemoryStack.stackPush()) {
			var budget = VkPhysicalDeviceMemoryBudgetPropertiesEXT.calloc(stack).sType$Default();
			var answer = VkPhysicalDeviceMemoryProperties2.calloc(stack).sType$Default().pNext(budget);
			VK12.vkGetPhysicalDeviceMemoryProperties2(device.vkDevice().getPhysicalDevice(), answer);
			var properties = answer.memoryProperties();
			long all = 0;
			long free = 0;
			for (int i = 0; i < properties.memoryHeapCount(); i++) {
				var heap = properties.memoryHeaps(i);
				// A small one next to it is only a window for the processor
				if ((heap.flags() & VK12.VK_MEMORY_HEAP_DEVICE_LOCAL_BIT) != 0 && heap.size() > all) {
					all = heap.size();
					free = Math.max(0, budget.heapBudget(i) - budget.heapUsage(i));
				}
			}
			return new Memory(all, free);
		}
	}

	@Override
	public GpuBuffer memory(String name, long size, int usage) {
		before.accept(size);
		return device.createBuffer(() -> name, usage | USAGE_STORAGE | GpuBuffer.USAGE_COPY_DST, size);
	}

	@Override
	public boolean hasPages() {
		return pages && wantsPages;
	}

	@Override
	public GpuBuffer pages(String name, long most, int usage) {
		return hasPages() ? new PagedBuffer(device, name, most, usage | USAGE_STORAGE | GpuBuffer.USAGE_COPY_DST) : null;
	}

	@Override
	public ComputeShader kernel(String name, String source, int pushed, ComputeShader.Slot... slots) {
		return new VulkanShader(device, name, source, pushed, slots);
	}

	@Override
	public ComputeCommands work() {
		return new VulkanCommands(device);
	}
}
