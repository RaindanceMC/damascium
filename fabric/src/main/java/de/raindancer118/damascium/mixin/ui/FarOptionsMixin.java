package de.raindancer118.damascium.mixin.ui;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import de.raindancer118.damascium.Distance;
import de.raindancer118.damascium.engine.Engine;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

/**
 * Lets the render distance in {@link Options} go farther than Minecraft's own renderer could, but never farther than ours can at the
 * moment.
 */
@Mixin(Options.class)
abstract class FarOptionsMixin {
	@ModifyExpressionValue(
			method = "<init>",
			at = @At(value = "CONSTANT", args = "intValue=32", ordinal = 0),
			slice = @Slice(from = @At(value = "CONSTANT", args = "stringValue=options.renderDistance")))
	private int damascium$farther(int max) {
		return Distance.MOST;
	}

	@ModifyReturnValue(method = "getEffectiveRenderDistance", at = @At("RETURN"))
	private int damascium$asFarAsTheRendererGoes(int distance) {
		return Math.min(distance, Engine.farthest());
	}
}
