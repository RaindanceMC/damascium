package de.raindancer118.damascium.duel.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.mojang.renderpearl.backend.vulkan.VulkanGpuBuffer;
import de.raindancer118.damascium.duel.CardMemory;
import de.raindancer118.damascium.duel.Heaps;
import java.util.function.Supplier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Tells {@link CardMemory} what comes into being on the graphics card. */
@Mixin(VulkanDevice.class)
abstract class VulkanDeviceMixin {
	@Shadow
	@Final
	private long vma;

	@ModifyReturnValue(
			method = "createBuffer(Ljava/util/function/Supplier;IJ)Lcom/mojang/renderpearl/backend/vulkan/VulkanGpuBuffer;",
			at = @At("RETURN"))
	private VulkanGpuBuffer duel$remember(VulkanGpuBuffer buffer, @Local(argsOnly = true) Supplier<String> label) {
		CardMemory.add(() -> Heaps.tell(vma), label == null ? null : label.get(), buffer);
		return buffer;
	}

	@ModifyReturnValue(
			method = "createTexture(Ljava/lang/String;ILcom/mojang/renderpearl/api/GpuFormat;IIII)Lcom/mojang/renderpearl/api/textures/GpuTexture;",
			at = @At("RETURN"))
	private GpuTexture duel$remember(GpuTexture picture, @Local(argsOnly = true) String label) {
		CardMemory.add(() -> Heaps.tell(vma), label, picture);
		return picture;
	}
}
