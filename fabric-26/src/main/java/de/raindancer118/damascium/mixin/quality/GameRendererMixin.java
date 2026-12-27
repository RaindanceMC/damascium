package de.raindancer118.damascium.mixin.quality;

import de.raindancer118.damascium.engine.Grading;
import de.raindancer118.damascium.engine.Mood;
import de.raindancer118.damascium.engine.ScaledWorld;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The {@link Mood} of each picture, and what happens to it once the world is drawn. */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
	@Inject(method = "render", at = @At("HEAD"))
	private void damascium$begin(CallbackInfo ci) {
		Mood.next();
	}

	@Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;render"))
	private void damascium$shrink(CallbackInfo ci) {
		ScaledWorld.begin();
	}

	@Inject(
			method = "renderLevel",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;render", shift = At.Shift.AFTER))
	private void damascium$enlarge(CallbackInfo ci) {
		ScaledWorld.end();
	}

	@Inject(method = "render3dHud", at = @At("HEAD"))
	private void damascium$gather(CallbackInfo ci) {
		Grading.gather();
	}

	@Inject(method = "render3dHud", at = @At("TAIL"))
	private void damascium$finish(CallbackInfo ci) {
		Grading.finish();
	}
}
