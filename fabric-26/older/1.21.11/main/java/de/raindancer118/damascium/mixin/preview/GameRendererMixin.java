package de.raindancer118.damascium.mixin.preview;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import de.raindancer118.damascium.preview.Preview;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Leaves out the world while the preview covers all of it. */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
	@WrapWithCondition(
			method = "render",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;)V"))
	private boolean damascium$isWorldSeen(GameRenderer renderer, DeltaTracker delta) {
		return Preview.isDrawing() || !Preview.coversWorld();
	}

	/** Otherwise the preview could end up as the picture of the world in the list. */
	@WrapWithCondition(
			method = "render",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;tryTakeScreenshotIfNeeded()V"))
	private boolean damascium$isWorldDrawn(GameRenderer renderer) {
		return !Preview.isDrawing() && !Preview.coversWorld();
	}

	/** The middle of the picture belongs into the middle of the window next to the settings, that of the world as well. */
	@ModifyReturnValue(method = "getProjectionMatrix", at = @At("RETURN"))
	private Matrix4f damascium$center(Matrix4f projection) {
		Preview.center(projection);
		return projection;
	}
}
