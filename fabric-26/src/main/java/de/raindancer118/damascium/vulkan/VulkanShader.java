package de.raindancer118.damascium.vulkan;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.mojang.renderpearl.backend.vulkan.VulkanGpuBuffer;
import com.mojang.renderpearl.backend.vulkan.VulkanGpuSampler;
import com.mojang.renderpearl.backend.vulkan.VulkanGpuTextureView;
import com.mojang.renderpearl.backend.vulkan.VulkanUtils;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.shaderc.Shaderc;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkComputePipelineCreateInfo;
import org.lwjgl.vulkan.VkDescriptorBufferInfo;
import org.lwjgl.vulkan.VkDescriptorImageInfo;
import org.lwjgl.vulkan.VkDescriptorPoolCreateInfo;
import org.lwjgl.vulkan.VkDescriptorPoolSize;
import org.lwjgl.vulkan.VkDescriptorSetAllocateInfo;
import org.lwjgl.vulkan.VkDescriptorSetLayoutBinding;
import org.lwjgl.vulkan.VkDescriptorSetLayoutCreateInfo;
import org.lwjgl.vulkan.VkPipelineLayoutCreateInfo;
import org.lwjgl.vulkan.VkPushConstantRange;
import org.lwjgl.vulkan.VkShaderModuleCreateInfo;
import org.lwjgl.vulkan.VkWriteDescriptorSet;

/** A compute shader for Vulkan. */
final class VulkanShader extends ComputeShader {
	private final VulkanDevice device;
	private final long setLayout;
	final long layout;
	final long pipeline;

	VulkanShader(VulkanDevice device, String name, String source, int pushed, Slot[] slots) {
		super(pushed, slots);
		this.device = device;
		// Before anything has to be cleaned up
		long compiled = compile(name, source);
		try (var stack = MemoryStack.stackPush()) {
			var handle = stack.mallocLong(1);
			setLayout = createSetLayout(stack);
			var layoutInfo = VkPipelineLayoutCreateInfo.calloc(stack).sType$Default().pSetLayouts(stack.longs(setLayout));
			if (pushed > 0) {
				layoutInfo.pPushConstantRanges(
						VkPushConstantRange.calloc(1, stack).stageFlags(VK12.VK_SHADER_STAGE_COMPUTE_BIT).size(pushed));
			}
			check(VK12.vkCreatePipelineLayout(device.vkDevice(), layoutInfo, null, handle), name);
			layout = handle.get(0);
			var moduleInfo = VkShaderModuleCreateInfo.calloc(stack).sType$Default().pCode(Shaderc.shaderc_result_get_bytes(compiled));
			check(VK12.vkCreateShaderModule(device.vkDevice(), moduleInfo, null, handle), name);
			long module = handle.get(0);
			var info = VkComputePipelineCreateInfo.calloc(1, stack).sType$Default().layout(layout);
			info.stage().sType$Default().stage(VK12.VK_SHADER_STAGE_COMPUTE_BIT).module(module).pName(stack.ASCII("main"));
			int result = VK12.vkCreateComputePipelines(device.vkDevice(), VK12.VK_NULL_HANDLE, info, null, handle);
			VK12.vkDestroyShaderModule(device.vkDevice(), module, null);
			check(result, name);
			pipeline = handle.get(0);
			device.instance().debug().setObjectName(device.vkDevice(), VK12.VK_OBJECT_TYPE_PIPELINE, pipeline, name);
		} finally {
			Shaderc.shaderc_result_release(compiled);
		}
	}

	private void check(int result, String name) {
		VulkanUtils.crashIfFailure(device, result, "Cannot create " + name);
	}

	private static long compile(String name, String source) {
		long compiler = Shaderc.shaderc_compiler_initialize();
		long options = Shaderc.shaderc_compile_options_initialize();
		try {
			Shaderc.shaderc_compile_options_set_target_env(options, Shaderc.shaderc_target_env_vulkan,
					Shaderc.shaderc_env_version_vulkan_1_2);
			Shaderc.shaderc_compile_options_set_optimization_level(options, Shaderc.shaderc_optimization_level_performance);
			long result = Shaderc.shaderc_compile_into_spv(compiler, "#version 450\n" + source, Shaderc.shaderc_compute_shader, name,
					"main", options);
			if (Shaderc.shaderc_result_get_compilation_status(result) != Shaderc.shaderc_compilation_status_success) {
				var message = Shaderc.shaderc_result_get_error_message(result);
				Shaderc.shaderc_result_release(result);
				throw new IllegalStateException(name + " does not compile: " + message);
			}
			return result;
		} finally {
			Shaderc.shaderc_compile_options_release(options);
			Shaderc.shaderc_compiler_release(compiler);
		}
	}

	private long createSetLayout(MemoryStack stack) {
		var bindings = VkDescriptorSetLayoutBinding.calloc(slots.length, stack);
		for (int i = 0; i < slots.length; i++) {
			if (slots[i] != Slot.NONE) {
				bindings.get().binding(i).descriptorType(type(slots[i])).descriptorCount(1).stageFlags(VK12.VK_SHADER_STAGE_COMPUTE_BIT);
			}
		}
		bindings.flip();
		var handle = stack.mallocLong(1);
		var info = VkDescriptorSetLayoutCreateInfo.calloc(stack).sType$Default().pBindings(bindings);
		check(VK12.vkCreateDescriptorSetLayout(device.vkDevice(), info, null, handle), "the slots");
		return handle.get(0);
	}

	private static int type(Slot slot) {
		return switch (slot) {
			case NONE -> throw new IllegalArgumentException("Nothing has no type");
			case STORAGE -> VK12.VK_DESCRIPTOR_TYPE_STORAGE_BUFFER;
			case UNIFORM -> VK12.VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER;
			case PICTURE -> VK12.VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER;
		};
	}

	@Override
	Bound bind(Object[] things) {
		return new Filled(things);
	}

	@Override
	public void close() {
		device.createCommandEncoder().queueForDestroy(() -> {
			VK12.vkDestroyPipeline(device.vkDevice(), pipeline, null);
			VK12.vkDestroyPipelineLayout(device.vkDevice(), layout, null);
			VK12.vkDestroyDescriptorSetLayout(device.vkDevice(), setLayout, null);
		});
	}

	/** With a set of descriptors, which costs something. */
	final class Filled extends Bound {
		private final long pool;
		final long set;

		private Filled(Object[] things) {
			try (var stack = MemoryStack.stackPush()) {
				var handle = stack.mallocLong(1);
				var sizes = VkDescriptorPoolSize.calloc(slots.length, stack);
				for (var slot : slots) {
					if (slot != Slot.NONE) {
						sizes.get().type(type(slot)).descriptorCount(1);
					}
				}
				sizes.flip();
				check(VK12.vkCreateDescriptorPool(device.vkDevice(),
						VkDescriptorPoolCreateInfo.calloc(stack).sType$Default().maxSets(1).pPoolSizes(sizes), null, handle),
						"a place for the slots");
				pool = handle.get(0);
				var allocation = VkDescriptorSetAllocateInfo.calloc(stack).sType$Default().descriptorPool(pool)
						.pSetLayouts(stack.longs(setLayout));
				check(VK12.vkAllocateDescriptorSets(device.vkDevice(), allocation, handle), "the filled slots");
				set = handle.get(0);
				var writes = VkWriteDescriptorSet.calloc(slots.length, stack);
				for (int i = 0; i < slots.length; i++) {
					if (slots[i] == Slot.NONE) {
						continue;
					}
					var write = writes.get().sType$Default().dstSet(set).dstBinding(i).descriptorCount(1).descriptorType(type(slots[i]));
					if (slots[i] == Slot.PICTURE) {
						var nearest = (VulkanGpuSampler) RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
						write.pImageInfo(VkDescriptorImageInfo.calloc(1, stack).sampler(nearest.vkSampler())
								.imageView(((VulkanGpuTextureView) things[i]).vkImageView())
								.imageLayout(VK12.VK_IMAGE_LAYOUT_GENERAL));
					} else {
						write.pBufferInfo(VkDescriptorBufferInfo.calloc(1, stack).buffer(((VulkanGpuBuffer) things[i]).vkBuffer())
								.range(VK12.VK_WHOLE_SIZE));
					}
				}
				writes.flip();
				VK12.vkUpdateDescriptorSets(device.vkDevice(), writes, null);
			}
		}

		VulkanShader kernel() {
			return VulkanShader.this;
		}

		@Override
		public void close() {
			device.createCommandEncoder().queueForDestroy(() -> VK12.vkDestroyDescriptorPool(device.vkDevice(), pool, null));
		}
	}
}
