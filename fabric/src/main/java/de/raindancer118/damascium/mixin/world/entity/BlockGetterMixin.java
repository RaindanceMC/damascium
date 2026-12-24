package de.raindancer118.damascium.mixin.world.entity;

import java.util.function.BiFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Lets rays pass through air without computing hits with its shape and its fluid. Most of what mobs look through is air. Lemma "rays" of
 * docs/proof/world.md.
 */
@Mixin(BlockGetter.class)
interface BlockGetterMixin {
	@ModifyArg(
			method = "clip",
			index = 3,
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/BlockGetter;traverseBlocks(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Ljava/lang/Object;Ljava/util/function/BiFunction;Ljava/util/function/Function;)Ljava/lang/Object;"))
	private BiFunction<ClipContext, BlockPos, BlockHitResult> damascium$skipAir(BiFunction<ClipContext, BlockPos, BlockHitResult> visitor) {
		var blocks = (BlockGetter) this;
		return (ray, pos) -> {
			var state = blocks.getBlockState(pos);
			return state.isAir() && state.getFluidState().isEmpty() && ray.getBlockShape(state, blocks, pos).isEmpty() ? null
					: visitor.apply(ray, pos);
		};
	}
}
