package de.raindancer118.damascium.world;

import de.raindancer118.damascium.ForeignMixins;
import java.io.Serializable;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.LavaFluid;
import net.minecraft.world.level.material.WaterFluid;
import net.minecraft.world.phys.shapes.Shapes;

/**
 * Answers whether a fluid can pass from one block to the next one. The mixin asks this before Minecraft computes how much of the fluid
 * would arrive there, which looks at up to six more blocks. Theorem 13 and the lemma "walls between fluids" of docs/proof/world.md.
 */
public final class FluidFlow {
	private static final Set<Class<?>> VANILLA_FLUIDS = Set.of(WaterFluid.Source.class, WaterFluid.Flowing.class, LavaFluid.Source.class,
			LavaFluid.Flowing.class);

	/** What lies between two neighboring blocks. Unknown if Minecraft has to compare the shapes. */
	public enum Passage {
		OPEN, WALL, UNKNOWN
	}

	/** These have the signatures of the methods in {@code FlowingFluid}, so that {@link ForeignMixins#name} finds out their names. */
	private interface CanPassThrough extends Serializable {
		boolean test(FlowingFluid self, BlockGetter level, Fluid fluid, BlockPos from, BlockState fromState, Direction direction,
				BlockPos to, BlockState toState, FluidState toFluid);
	}

	/** Like {@link CanPassThrough}. */
	private interface CanSpreadTo extends Serializable {
		boolean test(FlowingFluid self, BlockGetter level, BlockPos from, BlockState fromState, Direction direction, BlockPos to,
				BlockState toState, FluidState toFluid, Fluid fluid);
	}

	/** Like {@link CanPassThrough}. */
	private interface IsWaterHole extends Serializable {
		boolean test(FlowingFluid self, BlockGetter level, Fluid fluid, BlockPos from, BlockState fromState, BlockPos to,
				BlockState toState);
	}

	/** Whether no other mod changes where a fluid can go. In a class of its own, so that it is only looked up after the mixins. */
	private static final class Vanilla {
		static final boolean ARE_WALLS_UNCHANGED = !ForeignMixins.isChanged(FlowingFluid.class, "damascium$simpleWalls");
		static final boolean IS_SPREADING_UNCHANGED = Stream
				.of("damascium$toTheSide", "damascium$down", ForeignMixins.name((CanPassThrough) FlowingFluid::canPassThrough),
						ForeignMixins.name((CanSpreadTo) FlowingFluid::canSpreadTo),
						ForeignMixins.name((IsWaterHole) FlowingFluid::isWaterHole))
				.noneMatch(method -> ForeignMixins.isChanged(FlowingFluid.class, method));
	}

	private FluidFlow() {}

	/** @return true if the theorem holds for this fluid, so its amount does not matter where it cannot go */
	public static boolean isKnown(FlowingFluid fluid) {
		return Vanilla.IS_SPREADING_UNCHANGED && VANILLA_FLUIDS.contains(fluid.getClass());
	}

	public static Passage between(BlockGetter level, BlockPos from, BlockState fromState, BlockPos to, BlockState toState) {
		return Vanilla.ARE_WALLS_UNCHANGED ? compareShapes(level, from, fromState, to, toState) : Passage.UNKNOWN;
	}

	static Passage compareShapes(BlockGetter level, BlockPos from, BlockState fromState, BlockPos to, BlockState toState) {
		var fromShape = fromState.getCollisionShape(level, from);
		var toShape = toState.getCollisionShape(level, to);
		if (fromShape == Shapes.block() || toShape == Shapes.block()) {
			return Passage.WALL;
		}
		return fromShape.isEmpty() && toShape.isEmpty() ? Passage.OPEN : Passage.UNKNOWN;
	}
}
