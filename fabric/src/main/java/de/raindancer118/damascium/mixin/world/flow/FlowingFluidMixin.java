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

/** Water does not work out how much of it would stand where it cannot go. */
@Mixin(FlowingFluid.class)
abstract class FlowingFluidMixin {
	@Shadow
	private boolean canPassThroughWall(Direction direction, BlockGetter level, BlockPos from, BlockState here, BlockPos to,
			BlockState there) {
		throw new AssertionError();
	}

	@Shadow
	private boolean isSourceBlockOfThisType(FluidState state) {
		throw new AssertionError();
	}

	@Inject(method = "canPassThroughWall", at = @At("HEAD"), cancellable = true)
	private void damascium$simpleWalls(Direction direction, BlockGetter level, BlockPos from, BlockState here, BlockPos to,
			BlockState there, CallbackInfoReturnable<Boolean> cir) {
		var way = FluidFlow.between(level, from, here, to, there);
		if (way != FluidFlow.Way.UNKNOWN) {
			cir.setReturnValue(way == FluidFlow.Way.OPEN);
		}
	}

	@WrapOperation(
			method = "getSpread",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/material/FlowingFluid;"
							+ "getNewLiquid(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/world/level/material/FluidState;"))
	private FluidState damascium$toTheSide(FlowingFluid self, Level level, BlockPos to, BlockState there, Operation<FluidState> amount,
			@Local(argsOnly = true) BlockPos from,
			@Local(argsOnly = true) BlockState here, @Local Direction direction) {
		if (FluidFlow.areKnown(self)
				&& (isSourceBlockOfThisType(there.getFluidState()) || !canPassThroughWall(direction, level, from, here, to, there))) {
			return Fluids.EMPTY.defaultFluidState();
		}
		return amount.call(self, level, to, there);
	}

	@WrapOperation(
			method = "spread",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/material/FlowingFluid;"
							+ "getNewLiquid(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/world/level/material/FluidState;"))
	private FluidState damascium$down(FlowingFluid self, Level level, BlockPos to, BlockState there, Operation<FluidState> amount,
			@Local(argsOnly = true) BlockPos from,
			@Local(ordinal = 0) BlockState here) {
		if (FluidFlow.areKnown(self) && !canPassThroughWall(Direction.DOWN, level, from, here, to, there)) {
			return Fluids.EMPTY.defaultFluidState();
		}
		return amount.call(self, level, to, there);
	}
}
