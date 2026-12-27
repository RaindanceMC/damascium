package de.raindancer118.damascium.duel.mixin;

import de.raindancer118.damascium.duel.DrawnQuads;
import de.raindancer118.damascium.duel.Duel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * While the view stays the same the engine leaves out what is hidden without asking {@link TrialMixin}. So for {@link Duel#everything} each
 * view is a new one, and nobody has thought about where one can see from there.
 */
@Pseudo
@Mixin(targets = "de.raindancer118.damascium.engine.ComputeRenderer", remap = false)
abstract class ComputeRendererMixin {
	@Shadow
	private boolean isSameView;
	@Shadow
	private boolean isNear;

	@Inject(method = "startFrame", at = @At("TAIL"))
	private void duel$start(CallbackInfo ci) {
		DrawnQuads.nextFrame();
		if (Duel.wantsEverything()) {
			isSameView = false;
			isNear = false;
		}
	}
}
