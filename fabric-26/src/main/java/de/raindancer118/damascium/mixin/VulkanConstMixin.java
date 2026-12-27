package de.raindancer118.damascium.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.renderpearl.backend.vulkan.VulkanConst;
import de.raindancer118.damascium.vulkan.ComputeDevice;
import org.lwjgl.vulkan.VK12;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Lets a buffer be written by compute shaders, which Minecraft has no word for. See {@link ComputeDevice#USAGE_STORAGE}. */
@Mixin(VulkanConst.class)
abstract class VulkanConstMixin {
	@ModifyReturnValue(method = "bufferUsageToVk", at = @At("RETURN"))
	private static int damascium$storage(int vulkan, int usage) {
		return (usage & ComputeDevice.USAGE_STORAGE) == 0 ? vulkan : vulkan | VK12.VK_BUFFER_USAGE_STORAGE_BUFFER_BIT;
	}
}
