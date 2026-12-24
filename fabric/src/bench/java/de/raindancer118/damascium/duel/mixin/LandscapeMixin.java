package de.raindancer118.damascium.duel.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import de.raindancer118.damascium.duel.Causes;
import de.raindancer118.damascium.duel.Parts;
import de.raindancer118.damascium.duel.Reveal;
import de.raindancer118.damascium.engine.ShadowProof;
import java.util.stream.IntStream;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** What the engine does between frames: how often it searches and lists, and how long that takes. */
@Mixin(targets = "de.raindancer118.damascium.engine.Landscape", remap = false)
abstract class LandscapeMixin {
	@Shadow
	@Final
	private boolean[] dirty;

	/** The proof wants to know what is in the sections nobody can see. */
	@ModifyExpressionValue(
			method = "buildInView",
			at = @At(value = "INVOKE", target = "Lde/raindancer118/damascium/engine/Reachable;all()[I"))
	private int[] duel$buildEverything(int[] all) {
		return ShadowProof.IS_WANTED ? IntStream.range(0, dirty.length).toArray() : all;
	}

	@Inject(method = {"update", "listSections"}, at = @At("HEAD"), cancellable = true)
	private void duel$freeze(CallbackInfo ci) {
		if (Reveal.frozen) {
			ci.cancel();
		}
	}

	@Inject(method = "listSections", at = @At("HEAD"))
	private void duel$lists(CallbackInfo ci) {
		Causes.LIST.happened();
	}

	@Inject(method = "takeResult", at = @At("HEAD"))
	private void duel$searched(CallbackInfo ci) {
		Causes.SEARCH.happened();
	}

	@Inject(method = {"search", "listSections"}, at = @At("HEAD"))
	private void duel$reaches(CallbackInfo ci) {
		Parts.REACH.begin();
	}

	@Inject(method = {"search", "listSections"}, at = @At("RETURN"))
	private void duel$reached(CallbackInfo ci) {
		Parts.REACH.end();
	}

	@Inject(method = "schedule", at = @At("HEAD"))
	private void duel$schedules(CallbackInfo ci) {
		Parts.SCHEDULE.begin();
	}

	@Inject(method = "schedule", at = @At("RETURN"))
	private void duel$scheduled(CallbackInfo ci) {
		Parts.SCHEDULE.end();
	}

	@Inject(method = "update", at = @At("HEAD"))
	private void duel$begins(CallbackInfo ci) {
		Parts.LANDSCAPE.begin();
	}

	@Inject(method = "update", at = @At("RETURN"))
	private void duel$ends(CallbackInfo ci) {
		Parts.LANDSCAPE.end();
	}
}
