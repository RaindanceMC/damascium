package de.raindancer118.damascium.mixin.ui;

import de.raindancer118.damascium.ui.LastPlace;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells {@link LastPlace} when {@link GameRenderer} has finished the world, and hand and interface are still missing. */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
	@Inject(
			method = "renderLevel",
			at = @At(
					value = "INVOKE_STRING",
					target = "Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V",
					args = "ldc=hand"))
	private void damascium$worldDrawn(DeltaTracker delta, CallbackInfo ci) {
		LastPlace.onWorldDrawn();
	}
}
