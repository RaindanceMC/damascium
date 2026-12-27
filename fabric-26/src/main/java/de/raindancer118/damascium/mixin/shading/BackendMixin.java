package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.device.GpuBackend;
import de.raindancer118.damascium.shading.Shading;
import net.minecraft.client.Minecraft;
import net.minecraft.client.PreferredGraphicsApi;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Packs are written for OpenGL. Whoever has chosen one gets it, as long as they did not ask Minecraft for something else. */
@Mixin(Minecraft.class)
abstract class BackendMixin {
	@WrapOperation(
			method = "<init>",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/PreferredGraphicsApi;getBackendsToTry()[Lcom/mojang/renderpearl/api/device/GpuBackend;"))
	private GpuBackend[] damascium$forPacks(PreferredGraphicsApi wish, Operation<GpuBackend[]> original) {
		boolean isOurs = wish == PreferredGraphicsApi.DEFAULT && !Shading.selected().isEmpty();
		return original.call(isOurs ? PreferredGraphicsApi.OPENGL : wish);
	}
}
