package de.raindancer118.damascium.mixin.horizon;

import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.horizon.GameAround;
import de.raindancer118.damascium.horizon.Horizon;
import de.raindancer118.damascium.preview.Preview;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells {@link Horizon} what happens in the world. */
@Mixin(LevelExtractor.class)
abstract class LevelExtractorMixin {
	@Inject(method = "setLevel", at = @At("HEAD"))
	private void damascium$enter(ClientLevel level, CallbackInfo ci) {
		if (!Preview.isDrawing()) {
			Horizon.enter(level);
		}
	}

	@Inject(method = "allChanged", at = @At("HEAD"))
	private void damascium$looksChanged(CallbackInfo ci) {
		if (!Preview.isDrawing()) {
			GameAround.looksChanged();
		}
	}

	@Inject(method = "blockChanged", at = @At("HEAD"))
	private void damascium$blockChanged(CallbackInfo ci, @Local(argsOnly = true) BlockPos pos) {
		if (Horizon.current() != null) {
			Horizon.current().blockChanged(pos.getX() >> 4, pos.getZ() >> 4);
		}
	}
}
