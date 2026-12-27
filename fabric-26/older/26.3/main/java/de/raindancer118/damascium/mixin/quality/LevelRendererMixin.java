package de.raindancer118.damascium.mixin.quality;

import de.raindancer118.damascium.Settings;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Rain, splashes and the sky with its sun, moon and stars can be switched off one by one. */
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
	/** NeoForge has two methods of that name, and only calls the second one. */
	@Inject(method = "addSkyPass*", at = @At("HEAD"), cancellable = true)
	private void damascium$sky(CallbackInfo ci) {
		if (!Settings.get().sky) {
			ci.cancel();
		}
	}
}
