package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.quality.DistanceFog;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The fog at the edge of the render distance can begin earlier or be switched off. */
@Mixin(FogRenderer.class)
abstract class FogRendererMixin {
	/** Right before Minecraft writes it down. */
	@Inject(
			method = "setupFog",
			at = @At(
					value = "INVOKE",
					target = "Lcom/mojang/blaze3d/systems/CommandEncoder;mapBuffer(Lcom/mojang/blaze3d/buffers/GpuBuffer;ZZ)Lcom/mojang/blaze3d/buffers/GpuBuffer$MappedView;"))
	private void damascium$end(CallbackInfoReturnable<Vector4f> cir, @Local FogData fog) {
		DistanceFog.change(fog, Settings.get());
	}
}
