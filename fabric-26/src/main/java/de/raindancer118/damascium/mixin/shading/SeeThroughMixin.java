package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.commands.RenderPass;
import de.raindancer118.damascium.shading.Frame;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher.PreparedFrame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Since 26.3 Minecraft draws the names behind walls, and the plates of all names, over the finished picture. Packs expect them where they
 * were before: below the letters, and early enough for the programs that work on the whole picture.
 */
@Mixin(LevelRenderer.class)
abstract class SeeThroughMixin {
	@Unique
	private boolean damascium$areDrawn;

	@Inject(method = "executeClassicTransparency", at = @At("HEAD"))
	private void damascium$early(CallbackInfo ci, @Local(argsOnly = true) PreparedFrame features, @Local(argsOnly = true) RenderPass pass) {
		damascium$areDrawn = Frame.isDrawing() && features.hasAnySeeThrough();
		if (damascium$areDrawn) {
			features.executeSeeThrough(pass);
		}
	}

	@WrapWithCondition(
			method = "lambda$addMainPass$0",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/LevelRenderer;executeSeeThrough(Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;Lcom/mojang/blaze3d/pipeline/RenderTarget;)V"))
	private boolean damascium$areMissing(LevelRenderer world, PreparedFrame features, RenderTarget target) {
		return !damascium$areDrawn;
	}
}
