package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import de.raindancer118.damascium.shaders.RenderStage;
import de.raindancer118.damascium.shading.Frame;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.feature.ParticleFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;

/** Draws particles when the shader pack wants them, see {@link Frame#drawsParticles}. */
@Mixin(ParticleFeatureRenderer.class)
abstract class ParticleFeatureRendererMixin {
	@WrapMethod(method = "render")
	private void damascium$inTime(SubmitNodeCollection things, boolean isLate, Operation<Void> original) {
		if (!Frame.isDrawing()) {
			original.call(things, isLate);
			return;
		}
		Frame.noEntity();
		Frame.stage(RenderStage.PARTICLES);
		if (Frame.drawsParticles(false, isLate)) {
			original.call(things, false);
		}
		if (Frame.drawsParticles(true, isLate)) {
			original.call(things, true);
		}
		Frame.stage(RenderStage.NONE);
	}
}
