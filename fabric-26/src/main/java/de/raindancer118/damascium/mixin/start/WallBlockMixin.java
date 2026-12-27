package de.raindancer118.damascium.mixin.start;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Computes the shapes of walls only once. All 25 walls have the same ones, which follow from six sizes and the values of the state, but
 * Minecraft joins them anew for each wall. The idea is ModernFix' (LGPL-3.0). Theorem 7 of docs/proof/start.md.
 */
@Mixin(WallBlock.class)
abstract class WallBlockMixin extends Block {
	@Unique
	private static final Map<List<Object>, VoxelShape> damascium$known = new ConcurrentHashMap<>();

	private WallBlockMixin(Properties properties) {
		super(properties);
	}

	@WrapOperation(
			method = "makeShapes",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/block/WallBlock;getShapeForEachState(Ljava/util/function/Function;[Lnet/minecraft/world/level/block/state/properties/Property;)Ljava/util/function/Function;"))
	private Function<BlockState, VoxelShape> damascium$share(WallBlock wall, Function<BlockState, VoxelShape> join, Property<?>[] ignored,
			Operation<Function<BlockState, VoxelShape>> original, @Local(argsOnly = true, ordinal = 0) float postHeight,
			@Local(argsOnly = true, ordinal = 1) float wallTop) {
		Function<BlockState, VoxelShape> known = state -> damascium$known
				.computeIfAbsent(List.of(postHeight, wallTop, state.getValue(WallBlock.UP),
						state.getValue(WallBlock.NORTH), state.getValue(WallBlock.EAST), state.getValue(WallBlock.SOUTH),
						state.getValue(WallBlock.WEST)), key -> join.apply(state));
		return original.call(wall, known, ignored);
	}
}
