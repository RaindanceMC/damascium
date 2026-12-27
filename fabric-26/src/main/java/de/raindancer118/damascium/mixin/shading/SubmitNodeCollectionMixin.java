package de.raindancer118.damascium.mixin.shading;

import de.raindancer118.damascium.shading.Frame;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.feature.QuadParticleFeatureRenderer;
import net.minecraft.client.renderer.feature.phase.SimpleFeatureRenderPhase;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws particles when the shader pack wants them, see {@link Frame#drawsParticles}. */
@Mixin(SubmitNodeCollection.class)
abstract class SubmitNodeCollectionMixin {
	@Shadow
	@Final
	public SimpleFeatureRenderPhase solid;
	@Shadow
	@Final
	public SimpleFeatureRenderPhase afterTerrain;

	@Inject(method = "submitQuadParticleGroup", at = @At("HEAD"), cancellable = true)
	private void damascium$inTime(QuadParticleRenderState particles, CallbackInfo ci) {
		if (Frame.isDrawing()) {
			damascium$submit(particles, false);
			damascium$submit(particles, true);
			ci.cancel();
		}
	}

	@Unique
	private void damascium$submit(QuadParticleRenderState particles, boolean isTranslucent) {
		(Frame.drawsParticles(isTranslucent, false) ? solid : afterTerrain)
				.submit(new QuadParticleFeatureRenderer.Submit(particles, isTranslucent));
	}
}
