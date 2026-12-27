package de.raindancer118.damascium.mixin.shading;

import de.raindancer118.damascium.shading.Submitted;
import de.raindancer118.damascium.shading.VertexMarks;
import net.minecraft.client.renderer.SubmitNodeStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Minecraft notes down what there is to draw and draws it later, sorted. So each note remembers what it belongs to. */
@Mixin({SubmitNodeStorage.BlockModelSubmit.class, SubmitNodeStorage.CustomGeometrySubmit.class, SubmitNodeStorage.FlameSubmit.class,
	SubmitNodeStorage.ItemSubmit.class,
	SubmitNodeStorage.LeashSubmit.class, SubmitNodeStorage.ModelPartSubmit.class, SubmitNodeStorage.ModelSubmit.class,
	SubmitNodeStorage.MovingBlockSubmit.class,
	SubmitNodeStorage.NameTagSubmit.class, SubmitNodeStorage.ShadowSubmit.class, SubmitNodeStorage.TextSubmit.class,
	SubmitNodeStorage.BreakingBlockModelSubmit.class})
abstract class SubmitsMixin {
	/** Null without a pack. */
	@Unique
	private VertexMarks.Run damascium$owner;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void damascium$note(CallbackInfo ci) {
		damascium$owner = Submitted.now();
	}

	/** Whoever draws it asks for this first. */
	@Inject(method = "pose", at = @At("HEAD"))
	private void damascium$goOn(CallbackInfoReturnable<?> ci) {
		Submitted.goOn(damascium$owner);
	}
}
