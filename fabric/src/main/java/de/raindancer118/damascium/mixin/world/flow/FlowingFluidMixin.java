package de.raindancer118.damascium.mixin.world.flow;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.world.FluidFlow;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Does not compute how much of a fluid would arrive where it cannot go, see {@link FluidFlow}. */
@Mixin(FlowingFluid.class)
abstract class FlowingFluidMixin {
	@Shadow
	private boolean canPassThroughWall(Direction direction, BlockGetter level, BlockPos from, BlockState fromState, BlockPos to,
			BlockState toState) {
		throw new AssertionError();
	}

	@Shadow
	private boolean isSourceBlockOfThisType(FluidState state) {
		throw new AssertionError();
	}

	@Inject(method = "canPassThroughWall", at = @At("HEAD"), cancellable = true)
	private void damascium$simpleWalls(Direction direction, BlockGetter level, BlockPos from, BlockState fromState, BlockPos to,
			BlockState toState, CallbackInfoReturnable<Boolean> cir) {
		var passage = FluidFlow.between(level, from, fromState, to, toState);
		if (passage != FluidFlow.Passage.UNKNOWN) {
			cir.setReturnValue(passage == FluidFlow.Passage.OPEN);
		}
	}

	@WrapOperation(
			method = "getSpread",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/material/FlowingFluid;"
							+ "getNewLiquid(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/world/level/material/FluidState;"))
	private FluidState damascium$toTheSide(FlowingFluid self, Level level, BlockPos to, BlockState toState,
			Operation<FluidState> getNewLiquid, @Local(argsOnly = true) BlockPos from, @Local(argsOnly = true) BlockState fromState,
			@Local Direction direction) {
		if (FluidFlow.isKnown(self) && (isSourceBlockOfThisType(toState.getFluidState())
				|| !canPassThroughWall(direction, level, from, fromState, to, toState))) {
			return Fluids.EMPTY.defaultFluidState();
		}
		return getNewLiquid.call(self, level, to, toState);
	}

	@WrapOperation(
			method = "spread",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/material/FlowingFluid;"
							+ "getNewLiquid(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/world/level/material/FluidState;"))
	private FluidState damascium$down(FlowingFluid self, Level level, BlockPos to, BlockState toState, Operation<FluidState> getNewLiquid,
			@Local(argsOnly = true) BlockPos from, @Local(ordinal = 0) BlockState fromState) {
		if (FluidFlow.isKnown(self) && !canPassThroughWall(Direction.DOWN, level, from, fromState, to, toState)) {
			return Fluids.EMPTY.defaultFluidState();
		}
		return getNewLiquid.call(self, level, to, toState);
	}
}
