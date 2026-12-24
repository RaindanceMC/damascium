package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.Details;
import de.raindancer118.damascium.Settings;
import net.minecraft.client.renderer.texture.SpriteContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The animations of water, lava, fire, portals and other textures can be switched off. */
@Mixin(targets = "net.minecraft.client.renderer.texture.SpriteContents$Ticker")
abstract class TickerMixin {
	@Unique
	private Details.Motion damascium$motion;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void damascium$find(CallbackInfo ci, @Local(argsOnly = true) SpriteContents sprite) {
		damascium$motion = Details.Motion.of(sprite.name().getPath());
	}

	@Inject(method = "tickAndUpload", at = @At("HEAD"), cancellable = true)
	private void damascium$rest(CallbackInfo ci) {
		if (!damascium$motion.isOn(Settings.get())) {
			ci.cancel();
		}
	}
}
