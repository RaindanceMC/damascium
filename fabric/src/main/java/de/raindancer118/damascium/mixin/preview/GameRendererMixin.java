package de.raindancer118.damascium.mixin.preview;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import de.raindancer118.damascium.preview.Preview;
import de.raindancer118.damascium.shading.Shading;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the preview before the frame that shows it, and leaves out the world while the preview covers all of it. */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
	@Inject(method = "render", at = @At("HEAD"))
	private void damascium$drawPreview(DeltaTracker delta, boolean isInGame, CallbackInfo ci) {
		Preview.frame();
	}

	/** Nobody sees the world behind the preview, but another shader pack only gets its turn before a picture of the world. */
	@WrapWithCondition(
			method = "render",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;)V"))
	private boolean damascium$isWorldSeen(GameRenderer renderer, DeltaTracker delta) {
		return !Preview.coversWorld() || Shading.isWorking();
	}

	/** Otherwise the preview could end up as the picture of the world in the list. */
	@WrapWithCondition(
			method = "render",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;tryTakeScreenshotIfNeeded()V"))
	private boolean damascium$isWorldDrawn(GameRenderer renderer) {
		return !Preview.coversWorld();
	}

	@ModifyReturnValue(method = "getProjectionMatrix", at = @At("RETURN"))
	private Matrix4f damascium$centerPreview(Matrix4f projection) {
		return Preview.center(projection);
	}
}
