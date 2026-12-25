package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.batch.BlockEntityDistance;
import de.raindancer118.damascium.helpers.Lamps;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Applies the setting for how far away chests, signs and other block entities are drawn, and lets {@link Lamps} shine on them. */
@Mixin(BlockEntityRenderDispatcher.class)
abstract class BlockEntityRenderDispatcherMixin {
	@WrapOperation(
			method = "render",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/blockentity/BlockEntityRenderer;shouldRender(Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/phys/Vec3;)Z"))
	private <E extends BlockEntity> boolean damascium$nearby(BlockEntityRenderer<E> renderer, E blockEntity, Vec3 camera,
			Operation<Boolean> shouldRender) {
		return shouldRender.call(renderer, blockEntity, camera) && BlockEntityDistance.isWithinShare(renderer, blockEntity, camera);
	}

	@ModifyExpressionValue(
			method = "setupAndRender",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/LevelRenderer;getLightColor(Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;)I"))
	private static int damascium$lamps(int packed, @Local(argsOnly = true) BlockEntity blockEntity) {
		var pos = blockEntity.getBlockPos();
		return Lamps.count() == 0 ? packed : Lamps.brighten(packed, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
	}
}
