package de.raindancer118.damascium.mixin.card;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.pipeline.TextureTarget;
import de.raindancer118.damascium.card.LateTarget;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The outline of glowing mobs. Until 26.2 Minecraft clears it and puts it over the picture even if nothing glows. */
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
	/** In the picture that is drawn now, or was drawn last. While Minecraft still looks for them there may be some. */
	@Unique
	private boolean damascium$isGlowing;

	@WrapOperation(
			method = "initOutline",
			at = @At(value = "NEW", target = "(Ljava/lang/String;IIZ)Lcom/mojang/blaze3d/pipeline/TextureTarget;"))
	private TextureTarget damascium$later(String label, int width, int height, boolean useDepth, Operation<TextureTarget> original) {
		return new LateTarget(label, width, height, useDepth);
	}

	/** Minecraft only looks for glowing mobs if it could show them. */
	@Inject(method = "extractVisibleEntities", at = @At("HEAD"))
	private void damascium$lookForThem(CallbackInfo ci) {
		damascium$isGlowing = true;
	}

	@Inject(method = "addMainPass", at = @At("HEAD"))
	private void damascium$look(CallbackInfo ci, @Local(argsOnly = true) LevelRenderState state) {
		damascium$isGlowing = state.haveGlowingEntities;
	}

	@ModifyReturnValue(method = "shouldShowEntityOutlines", at = @At("RETURN"))
	private boolean damascium$onlyIfGlowing(boolean usual) {
		return usual && damascium$isGlowing;
	}
}
