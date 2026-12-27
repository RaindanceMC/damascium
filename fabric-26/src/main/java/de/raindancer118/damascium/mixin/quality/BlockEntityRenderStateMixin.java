package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.helpers.Lamps;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Lets {@link Lamps} shine on chests, signs and other block entities. */
@Mixin(BlockEntityRenderState.class)
abstract class BlockEntityRenderStateMixin {
	@ModifyExpressionValue(
			method = "extractBase",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/util/LightCoordsUtil;getLightCoords(Lnet/minecraft/world/level/BlockAndLightGetter;Lnet/minecraft/core/BlockPos;)I"))
	private static int damascium$lamps(int packed, @Local(argsOnly = true) BlockEntity blockEntity) {
		var pos = blockEntity.getBlockPos();
		return Lamps.count() == 0 ? packed : Lamps.brighten(packed, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
	}
}
