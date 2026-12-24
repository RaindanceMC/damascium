package de.raindancer118.damascium.duel.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import de.raindancer118.damascium.engine.PlainPasses;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "de.raindancer118.damascium.engine.PackPainter", remap = false)
abstract class PackPainterMixin {
	@ModifyReturnValue(method = "startOpaque", at = @At("RETURN"))
	private boolean duel$choose(boolean depthFirst) {
		return PlainPasses.depthFirst(depthFirst);
	}
}
