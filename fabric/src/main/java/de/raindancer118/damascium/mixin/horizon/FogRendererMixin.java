package de.raindancer118.damascium.mixin.horizon;

import de.raindancer118.damascium.horizon.Horizon;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.core.SectionPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Fog and sky look as if the render distance went as far as the {@link Horizon}. */
@Mixin(FogRenderer.class)
abstract class FogRendererMixin {
	@ModifyVariable(method = "setupFog", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private static float damascium$moveFog(float distance, Camera camera, FogRenderer.FogMode mode, float before, boolean isThick) {
		return isThick || !Horizon.isInPlaceOfChunks() ? distance
				: Math.max(distance, mode == FogRenderer.FogMode.FOG_SKY ? Horizon.reachOfSky() : Horizon.reach());
	}

	@ModifyVariable(method = "setupColor", at = @At("HEAD"), argsOnly = true)
	private static int damascium$clearSky(int renderDistance) {
		return Horizon.isInPlaceOfChunks() ? Math.max(renderDistance, SectionPos.blockToSectionCoord(Horizon.reachOfSky()))
				: renderDistance;
	}
}
