package de.raindancer118.damascium.duel.check.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import de.raindancer118.damascium.duel.check.Compare;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Where water and lava flow. */
@Mixin(FlowingFluid.class)
abstract class FlowsCheck {
	@Shadow
	protected abstract FluidState getNewLiquid(Level level, BlockPos pos, BlockState state);

	/** Around everything, as an answer given at the start never comes to the end of the method. */
	@WrapMethod(method = "canPassThroughWall")
	private boolean duel$wall(Direction direction, BlockGetter level, BlockPos from, BlockState here, BlockPos to, BlockState there,
			Operation<Boolean> answer) {
		boolean open = answer.call(direction, level, from, here, to, there);
		Compare.wall(direction, level, from, here, to, there, !open);
		return open;
	}

	@Inject(method = "getSpread", at = @At("RETURN"))
	private void duel$spread(Level level, BlockPos pos, BlockState state, CallbackInfoReturnable<Map<Direction, FluidState>> cir) {
		cir.getReturnValue().forEach((direction, amount) -> {
			var to = pos.relative(direction);
			Compare.amount(pos, direction, getNewLiquid(level, to, level.getBlockState(to)), amount);
		});
	}
}
