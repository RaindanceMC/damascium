package de.raindancer118.damascium.mixin.effects;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.commands.RenderPass;
import de.raindancer118.damascium.effects.Effects;
import de.raindancer118.damascium.effects.Movers;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the living world with the particles of the game, and the blocks that move with its block entities. */
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
	@Inject(method = "submitBlockEntities", at = @At("TAIL"))
	private void damascium$moving(PoseStack pose, LevelRenderState state, SubmitNodeCollector collector, CallbackInfo ci) {
		Movers.submit(collector, state.cameraRenderState.pos, state.worldPartialTicks);
		Effects.prepare(state.cameraRenderState.pos, state.worldPartialTicks);
	}

	@Inject(method = "executeSolid", at = @At("TAIL"))
	private void damascium$solid(CallbackInfo ci, @Local(argsOnly = true) RenderPass pass) {
		Effects.drawSolid(pass);
	}

	@Inject(
			method = "executeClassicTransparency",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;executeTranslucentAfterTerrain(Lcom/mojang/renderpearl/api/commands/RenderPass;)V",
					shift = At.Shift.AFTER))
	private void damascium$soft(CallbackInfo ci, @Local(argsOnly = true) RenderPass pass) {
		Effects.drawSoft(pass, null);
	}

	@Inject(
			method = "executeOit",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;executeOit(Lnet/minecraft/client/renderer/oit/OitStage;Lcom/mojang/renderpearl/api/commands/RenderPass;)V",
					shift = At.Shift.AFTER))
	private void damascium$softInStages(CallbackInfo ci, @Local RenderPass pass, @Local OitStage stage) {
		Effects.drawSoft(pass, stage);
	}
}
