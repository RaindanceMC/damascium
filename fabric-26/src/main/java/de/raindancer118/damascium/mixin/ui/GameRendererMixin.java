package de.raindancer118.damascium.mixin.ui;

import com.mojang.blaze3d.pipeline.ShaderSource;
import de.raindancer118.damascium.engine.EarlyShaders;
import de.raindancer118.damascium.preview.Preview;
import de.raindancer118.damascium.ui.LastPlace;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tells {@link LastPlace} when {@link GameRenderer} has finished the world, and hand and interface are still missing. Also has our shaders
 * ready for the first screen.
 */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
	@ModifyArg(
			method = "preloadUiShader",
			at = @At(
					value = "INVOKE",
					target = "Lcom/mojang/blaze3d/pipeline/PipelineCache;<init>(Lcom/mojang/blaze3d/pipeline/PipelineBuilder;Lcom/mojang/blaze3d/pipeline/ShaderSource;)V"))
	private static ShaderSource damascium$addOurs(ShaderSource minecrafts) {
		return new EarlyShaders(minecrafts);
	}

	@Inject(method = "render3dHud", at = @At("HEAD"))
	private void damascium$worldDrawn(CallbackInfo ci) {
		if (!Preview.isDrawing()) {
			LastPlace.onWorldDrawn();
		}
	}
}
