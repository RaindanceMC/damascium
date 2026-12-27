package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.Settings;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Applies the setting for how far away chests, signs and other block entities are drawn. */
@Mixin(BlockEntityRenderDispatcher.class)
abstract class BlockEntityRenderDispatcherMixin {
	/** Beacon beams and the like are meant to be seen from afar, they stay. NeoForge has two methods of that name. */
	@WrapOperation(
			method = "tryExtractRenderState*",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/blockentity/BlockEntityRenderer;shouldRender(Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/phys/Vec3;)Z"))
	private boolean damascium$nearby(BlockEntityRenderer<?, ?> renderer, BlockEntity blockEntity, Vec3 camera,
			Operation<Boolean> shouldRender) {
		int share = Settings.get().nearbyThings;
		return shouldRender.call(renderer, blockEntity, camera)
				&& (share >= 100 || renderer.shouldRenderOffScreen()
						|| Vec3.atCenterOf(blockEntity.getBlockPos()).closerThan(camera, renderer.getViewDistance() * share / 100.0));
	}
}
