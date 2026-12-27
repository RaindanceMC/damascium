package de.raindancer118.damascium.vulkan;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.backend.vulkan.VulkanCommandEncoder;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.mojang.renderpearl.backend.vulkan.VulkanGpuBuffer;
import com.mojang.renderpearl.backend.vulkan.VulkanUtils;
import java.nio.ByteBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.KHRSynchronization2;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkBufferCopy;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkDependencyInfo;
import org.lwjgl.vulkan.VkMemoryBarrier2;

/** Work in a command buffer of its own. */
final class VulkanCommands extends ComputeCommands {
	private static final long STAGES = KHRSynchronization2.VK_PIPELINE_STAGE_2_COMPUTE_SHADER_BIT_KHR
			| KHRSynchronization2.VK_PIPELINE_STAGE_2_ALL_TRANSFER_BIT_KHR;
	private static final long WRITES = KHRSynchronization2.VK_ACCESS_2_SHADER_WRITE_BIT_KHR
			| KHRSynchronization2.VK_ACCESS_2_TRANSFER_WRITE_BIT_KHR;
	private static final long USES = WRITES | KHRSynchronization2.VK_ACCESS_2_SHADER_READ_BIT_KHR
			| KHRSynchronization2.VK_ACCESS_2_UNIFORM_READ_BIT_KHR
			| KHRSynchronization2.VK_ACCESS_2_TRANSFER_READ_BIT_KHR | KHRSynchronization2.VK_ACCESS_2_INDIRECT_COMMAND_READ_BIT_KHR;

	private final VulkanDevice device;
	private final VkCommandBuffer commands;
	private VulkanShader current;

	VulkanCommands(VulkanDevice device) {
		this.device = device;
		commands = device.createCommandEncoder().allocateAndBeginTransientCommandBuffer();
	}

	private static long handle(GpuBuffer buffer) {
		if (buffer.isClosed()) {
			throw new IllegalStateException("A buffer that is gone. Temporary ones only last until the next submit");
		}
		return ((VulkanGpuBuffer) buffer).vkBuffer();
	}

	private void prepare(ComputeShader.Bound bound, int[] pushed) {
		var filled = (VulkanShader.Filled) bound;
		var kernel = filled.kernel();
		kernel.check(pushed);
		if (current != kernel) {
			VK12.vkCmdBindPipeline(commands, VK12.VK_PIPELINE_BIND_POINT_COMPUTE, kernel.pipeline);
			current = kernel;
		}
		try (var stack = MemoryStack.stackPush()) {
			VK12.vkCmdBindDescriptorSets(commands, VK12.VK_PIPELINE_BIND_POINT_COMPUTE, kernel.layout, 0, stack.longs(filled.set), null);
			if (pushed.length > 0) {
				VK12.vkCmdPushConstants(commands, kernel.layout, VK12.VK_SHADER_STAGE_COMPUTE_BIT, 0, stack.ints(pushed));
			}
		}
	}

	@Override
	public void run(ComputeShader.Bound kernel, int x, int y, int z, int... pushed) {
		prepare(kernel, pushed);
		VK12.vkCmdDispatch(commands, x, y, z);
	}

	@Override
	public void runAsTold(ComputeShader.Bound kernel, GpuBuffer groups, long offset, int... pushed) {
		prepare(kernel, pushed);
		VK12.vkCmdDispatchIndirect(commands, handle(groups), offset);
	}

	@Override
	public void write(GpuBuffer to, long offset, ByteBuffer data) {
		VK12.vkCmdUpdateBuffer(commands, handle(to), offset, data);
	}

	@Override
	public void fill(GpuBuffer buffer, long offset, long length, int value) {
		VK12.vkCmdFillBuffer(commands, handle(buffer), offset, length, value);
	}

	@Override
	public void copy(GpuBuffer from, long fromOffset, GpuBuffer to, long toOffset, long length) {
		try (var stack = MemoryStack.stackPush()) {
			VK12.vkCmdCopyBuffer(commands, handle(from), handle(to),
					VkBufferCopy.calloc(1, stack).srcOffset(fromOffset).dstOffset(toOffset).size(length));
		}
	}

	@Override
	public void barrier() {
		try (var stack = MemoryStack.stackPush()) {
			var barrier = VkMemoryBarrier2.calloc(1, stack).sType$Default().srcStageMask(STAGES).srcAccessMask(WRITES)
					.dstStageMask(STAGES | KHRSynchronization2.VK_PIPELINE_STAGE_2_DRAW_INDIRECT_BIT_KHR).dstAccessMask(USES);
			KHRSynchronization2.vkCmdPipelineBarrier2KHR(commands, VkDependencyInfo.calloc(stack).sType$Default().pMemoryBarriers(barrier));
		}
	}

	@Override
	public void finish() {
		try (var stack = MemoryStack.stackPush()) {
			VulkanCommandEncoder.memoryBarrier(commands, stack);
		}
		VulkanUtils.crashIfFailure(device, VK12.vkEndCommandBuffer(commands), "Cannot finish the commands");
		device.createCommandEncoder().execute(commands);
	}
}
