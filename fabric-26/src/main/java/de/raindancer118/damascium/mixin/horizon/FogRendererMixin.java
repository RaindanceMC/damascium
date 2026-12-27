package de.raindancer118.damascium.mixin.horizon;

import de.raindancer118.damascium.horizon.Horizon;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.core.SectionPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Fog and sky look as if the render distance went as far as the {@link Horizon}. */
@Mixin(FogRenderer.class)
abstract class FogRendererMixin {
	@ModifyVariable(method = "setupFog", at = @At("HEAD"), argsOnly = true)
	private int damascium$moveFog(int chunks) {
		return Horizon.isInPlaceOfChunks() ? Math.max(chunks, SectionPos.blockToSectionCoord(Horizon.reach())) : chunks;
	}
}
