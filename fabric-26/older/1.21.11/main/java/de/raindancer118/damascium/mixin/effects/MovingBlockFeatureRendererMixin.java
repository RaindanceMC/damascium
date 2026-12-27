package de.raindancer118.damascium.mixin.effects;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.effects.MovingPart;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.client.renderer.feature.BlockFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The wings of a gate move on their own. Until 26.2 all kinds of blocks have the same renderer. */
@Mixin(BlockFeatureRenderer.class)
abstract class MovingBlockFeatureRendererMixin {
	@ModifyExpressionValue(
			method = "render",
			at = @At(
					value = "INVOKE",
					ordinal = 0,
					target = "Lnet/minecraft/client/renderer/block/BlockRenderDispatcher;getBlockModel(Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/client/renderer/block/model/BlockStateModel;"))
	private BlockStateModel damascium$part(BlockStateModel whole, @Local MovingBlockRenderState state) {
		return state instanceof MovingPart part ? part.of(whole) : whole;
	}
}
