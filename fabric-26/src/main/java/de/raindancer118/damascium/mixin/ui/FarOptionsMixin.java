package de.raindancer118.damascium.mixin.ui;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import de.raindancer118.damascium.Distance;
import de.raindancer118.damascium.engine.Engine;
import de.raindancer118.damascium.ui.DistanceRange;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Slice;

/**
 * Lets the render distance in {@link Options} go farther than Minecraft's own renderer could, but never farther than ours can at the
 * moment.
 */
@Mixin(Options.class)
abstract class FarOptionsMixin {
	@ModifyArg(
			method = "<init>",
			index = 3,
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/OptionInstance;<init>(Ljava/lang/String;Lnet/minecraft/client/OptionInstance$TooltipSupplier;Lnet/minecraft/client/OptionInstance$CaptionBasedToString;Lnet/minecraft/client/OptionInstance$ValueSet;Ljava/lang/Object;Lnet/minecraft/client/OptionInstance$ValueUpdateListener;)V",
					ordinal = 0),
			slice = @Slice(from = @At(value = "CONSTANT", args = "stringValue=options.renderDistance")))
	private OptionInstance.ValueSet<Integer> damascium$farther(OptionInstance.ValueSet<Integer> minecrafts) {
		boolean isShortOfMemory = minecrafts.validateValue(Distance.MINECRAFTS_MOST).isEmpty();
		return isShortOfMemory ? minecrafts : new DistanceRange();
	}

	@ModifyArg(
			method = "<init>",
			index = 2,
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/OptionInstance;<init>(Ljava/lang/String;Lnet/minecraft/client/OptionInstance$TooltipSupplier;Lnet/minecraft/client/OptionInstance$CaptionBasedToString;Lnet/minecraft/client/OptionInstance$ValueSet;Ljava/lang/Object;Lnet/minecraft/client/OptionInstance$ValueUpdateListener;)V",
					ordinal = 0),
			slice = @Slice(from = @At(value = "CONSTANT", args = "stringValue=options.renderDistance")))
	private OptionInstance.CaptionBasedToString<Integer> damascium$label(OptionInstance.CaptionBasedToString<Integer> minecrafts) {
		return (caption, distance) -> distance > Engine.farthest() ? DistanceRange.limited(caption, distance, Engine.farthest())
				: minecrafts.toString(caption, distance);
	}

	@ModifyReturnValue(method = "getEffectiveRenderDistance", at = @At("RETURN"))
	private int damascium$asFarAsTheRendererGoes(int distance) {
		return Math.min(distance, Engine.farthest());
	}
}
