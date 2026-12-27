package de.raindancer118.damascium.mixin.shading;

import de.raindancer118.damascium.shading.Frame;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells the shader pack what happens to the world. */
@Mixin(LevelExtractor.class)
abstract class LevelExtractorMixin {
	@Inject(method = "setLevel", at = @At("HEAD"))
	private void damascium$leave(ClientLevel next, CallbackInfo ci) {
		if (next == null) {
			Frame.worldLeft();
		}
	}

	@Inject(method = "blockChanged", at = @At("HEAD"))
	private void damascium$blockChanged(BlockPos pos, int flags, CallbackInfo ci) {
		Frame.blockChanged(pos);
	}
}
