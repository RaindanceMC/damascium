package de.raindancer118.damascium.mixin.quality;

import de.raindancer118.damascium.looks.BlockLooks;
import java.util.Map;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Gives blocks the shapes of the settings, see {@link BlockLooks}. */
@Mixin(BlockModelShaper.class)
abstract class BlockModelShaperMixin {
	@ModifyVariable(method = "replaceCache", at = @At("HEAD"), argsOnly = true)
	private Map<BlockState, BlockStateModel> damascium$dress(Map<BlockState, BlockStateModel> models) {
		return BlockLooks.dress(models);
	}
}
