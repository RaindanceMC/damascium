package de.raindancer118.damascium.mixin.shading;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.backend.opengl.GlRenderPipeline;
import de.raindancer118.damascium.shading.Described;
import de.raindancer118.damascium.shading.GameDraw;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Remembers what a pipeline was made from, and tells the shader pack when it is set up. */
@Mixin(GlRenderPipeline.class)
abstract class GlRenderPipelineMixin implements Described {
	@Unique
	private RenderPipeline damascium$description;
	@Unique
	private Object2IntMap<String> damascium$places;

	@Inject(method = "bind", at = @At("RETURN"))
	private void damascium$setUp(CallbackInfo ci) {
		if (damascium$description != null) {
			GameDraw.setUp(damascium$description);
		}
	}

	@Override
	public RenderPipeline damascium$description() {
		return damascium$description;
	}

	@Override
	public Object2IntMap<String> damascium$places() {
		return damascium$places;
	}

	@Override
	public void damascium$describe(RenderPipeline description, Object2IntMap<String> places) {
		damascium$description = description;
		damascium$places = places;
	}
}
