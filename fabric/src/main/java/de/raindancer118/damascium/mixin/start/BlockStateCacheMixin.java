package de.raindancer118.damascium.mixin.start;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import de.raindancer118.damascium.memory.SturdyFaces;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Asks {@link SturdyFaces} which sides of a block can carry something, in place of 18 comparisons of shapes per state. */
@Mixin(BlockBehaviour.BlockStateBase.Cache.class)
abstract class BlockStateCacheMixin {
	@WrapOperation(
			method = "<init>",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/block/SupportType;isSupporting(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Z"))
	private boolean damascium$askOnce(SupportType type, BlockState state, BlockGetter level, BlockPos pos, Direction side,
			Operation<Boolean> original, @Share("answers") LocalRef<Integer> answers) {
		if (answers.get() == null) {
			answers.set(SturdyFaces.of(state, level, pos));
		}
		return (answers.get() & SturdyFaces.bit(side, type)) != 0;
	}
}
