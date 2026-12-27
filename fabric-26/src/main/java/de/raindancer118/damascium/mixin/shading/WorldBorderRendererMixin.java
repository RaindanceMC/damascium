package de.raindancer118.damascium.mixin.shading;

import de.raindancer118.damascium.shaders.RenderStage;
import de.raindancer118.damascium.shading.Frame;
import net.minecraft.client.renderer.WorldBorderRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells the shader pack that the border of the world comes next. */
@Mixin(WorldBorderRenderer.class)
abstract class WorldBorderRendererMixin {
	@Inject(method = "render", at = @At("HEAD"))
	private void damascium$border(CallbackInfo ci) {
		Frame.stage(RenderStage.WORLD_BORDER);
	}
}
