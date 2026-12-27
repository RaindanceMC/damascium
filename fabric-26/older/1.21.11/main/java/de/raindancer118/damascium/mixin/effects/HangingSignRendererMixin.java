package de.raindancer118.damascium.mixin.effects;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.effects.Board;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.AbstractSignRenderer;
import net.minecraft.client.renderer.blockentity.HangingSignRenderer;
import net.minecraft.client.renderer.blockentity.state.SignRenderState;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lets signs swing around the points they hang on. */
@Mixin(AbstractSignRenderer.class)
abstract class HangingSignRendererMixin {
	@Inject(
			method = "submitSignWithText",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/blockentity/AbstractSignRenderer;translateSign(Lcom/mojang/blaze3d/vertex/PoseStack;FLnet/minecraft/world/level/block/state/BlockState;)V"))
	private void damascium$swing(CallbackInfo ci, @Local(argsOnly = true) SignRenderState state, @Local(argsOnly = true) PoseStack pose) {
		var game = Minecraft.getInstance();
		if ((Object) this instanceof HangingSignRenderer && game.level != null
				&& game.level.getBlockEntity(state.blockPos) instanceof SignBlockEntity sign) {
			var board = Board.of(sign);
			if (board != null) {
				board.swing(pose, game.getDeltaTracker().getGameTimeDeltaPartialTick(false));
			}
		}
	}
}
