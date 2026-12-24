package de.raindancer118.damascium.mixin.quality;

import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.Details;
import de.raindancer118.damascium.Settings;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The fog at the edge of the render distance can begin earlier or be switched off. */
@Mixin(FogRenderer.class)
abstract class FogRendererMixin {
	/** Only the fog at the end of the view. That in water, lava, the Nether and of effects belongs to the game. */
	@Inject(method = "setupFog", at = @At("RETURN"))
	private static void damascium$end(Camera camera, FogRenderer.FogMode mode, float distance, boolean isThick, float partialTick,
			CallbackInfo ci) {
		var settings = Settings.get();
		if (settings.fog && settings.fogStart == 100 || mode != FogRenderer.FogMode.FOG_TERRAIN || isThick
				|| RenderSystem.getShaderFogEnd() != distance
				|| RenderSystem.getShaderFogStart() != Details.usualFogStart(distance)) {
			return;
		}
		RenderSystem.setShaderFogStart(settings.fog ? Details.usualFogStart(distance) * settings.fogStart / 100 : Details.NO_FOG);
		if (!settings.fog) {
			RenderSystem.setShaderFogEnd(Details.NO_FOG);
		}
	}
}
