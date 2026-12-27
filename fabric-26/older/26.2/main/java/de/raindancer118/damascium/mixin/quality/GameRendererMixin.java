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

	@Inject(
			method = "renderLevel",
			at = @At(
					value = "INVOKE_STRING",
					target = "Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V",
					args = "ldc=level"))
	private void damascium$shrink(CallbackInfo ci) {
		ScaledWorld.begin();
	}

	/** Before the hand gets a depth of its own. */
	@Inject(
			method = "renderLevel",
			at = @At(
					value = "INVOKE_STRING",
					target = "Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V",
					args = "ldc=hand"))
	private void damascium$gather(CallbackInfo ci) {
		ScaledWorld.end();
		Grading.gather();
	}

	@Inject(method = "renderLevel", at = @At("TAIL"))
	private void damascium$finish(CallbackInfo ci) {
		Grading.finish();
	}
}
