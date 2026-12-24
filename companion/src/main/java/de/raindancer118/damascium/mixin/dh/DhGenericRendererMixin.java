package de.raindancer118.damascium.mixin.dh;

import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiRenderParam;
import com.seibel.distanthorizons.common.render.openGl.generic.GlGenericObjectRenderer;
import de.raindancer118.damascium.Damascium;
import de.raindancer118.damascium.lod.IrisLods;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lights the LODs before anything is painted over them. */
@Mixin(value = GlGenericObjectRenderer.class, remap = false)
abstract class DhGenericRendererMixin {
	/** Beacon beams and clouds are painted over LODs, so the LODs below need their colour first. */
	@Inject(method = "preRender", at = @At("HEAD"))
	private void damascium$lightBelow(DhApiRenderParam param, CallbackInfo ci) {
		if (Damascium.IRIS) {
			IrisLods.light();
		}
	}
}
