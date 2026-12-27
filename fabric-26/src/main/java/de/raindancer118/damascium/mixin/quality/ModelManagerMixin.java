package de.raindancer118.damascium.mixin.quality;

import de.raindancer118.damascium.looks.BlockLooks;
import java.util.Map;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Gives blocks the shapes of the settings, see {@link BlockLooks}. */
@Mixin(ModelManager.class)
abstract class ModelManagerMixin {
	@ModifyArg(
			method = "apply",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/block/BlockStateModelSet;<init>"
							+ "(Ljava/util/Map;Lnet/minecraft/client/renderer/block/dispatch/BlockStateModel;)V"))
	private Map<BlockState, BlockStateModel> damascium$dress(Map<BlockState, BlockStateModel> models) {
		return BlockLooks.dress(models);
	}
}
