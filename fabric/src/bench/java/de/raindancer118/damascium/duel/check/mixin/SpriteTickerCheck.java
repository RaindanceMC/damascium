package de.raindancer118.damascium.duel.check.mixin;

import de.raindancer118.damascium.duel.check.Atlas;
import net.minecraft.client.renderer.texture.SpriteContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Remembers which textures move, for {@link Atlas}. */
@Mixin(SpriteContents.Ticker.class)
abstract class SpriteTickerCheck {
	@Inject(method = "tickAndUpload", at = @At("HEAD"))
	private void duel$remember(int x, int y, CallbackInfo ci) {
		Atlas.ticks((SpriteContents.Ticker) (Object) this);
	}
}
