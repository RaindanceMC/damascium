package de.raindancer118.damascium.duel.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import de.raindancer118.damascium.duel.Causes;
import de.raindancer118.damascium.duel.Parts;
import de.raindancer118.damascium.duel.Reveal;
import de.raindancer118.damascium.engine.Proof;
import java.util.stream.IntStream;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "de.raindancer118.damascium.engine.Landscape", remap = false)
abstract class LandscapeMixin {
	@Shadow
	@Final
	private boolean[] dirty;

	/** The proof wants to know what is in the sections nobody can see. */
	@ModifyExpressionValue(
			method = "buildInView",
			at = @At(value = "INVOKE", target = "Lde/raindancer118/damascium/engine/Reach$Result;all()[I"))
	private int[] duel$buildEverything(int[] all) {
		return Proof.SHADOW ? IntStream.range(0, dirty.length).toArray() : all;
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

	@Inject(method = "upload", at = @At("HEAD"))
	private void duel$uploads(CallbackInfo ci) {
		Parts.UPLOAD.begin();
	}

	@Inject(method = "upload", at = @At("RETURN"))
	private void duel$uploaded(CallbackInfo ci) {
		Parts.UPLOAD.end();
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
