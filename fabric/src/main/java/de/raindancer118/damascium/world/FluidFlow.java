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

/** Asks whether a fluid can go somewhere before Minecraft works out how much of it would. See docs/proof/world.md, theorem 13. */
public final class FluidFlow {
	private static final Set<Class<?>> KNOWN = Set.of(WaterFluid.Source.class, WaterFluid.Flowing.class, LavaFluid.Source.class,
			LavaFluid.Flowing.class);

	public enum Way {
		OPEN, WALL, UNKNOWN
	}

	private interface Passing extends Serializable {
		boolean ask(FlowingFluid self, BlockGetter level, Fluid fluid, BlockPos from, BlockState here, Direction direction, BlockPos to,
				BlockState there, FluidState wet);
	}

	private interface Spreading extends Serializable {
		boolean ask(FlowingFluid self, BlockGetter level, BlockPos from, BlockState here, Direction direction, BlockPos to,
				BlockState there, FluidState wet, Fluid fluid);
	}

	private interface Falling extends Serializable {
		boolean ask(FlowingFluid self, BlockGetter level, Fluid fluid, BlockPos from, BlockState here, BlockPos to, BlockState there);
	}

	/** Whether nobody else has a say in where a fluid can go. */
	private static final class Theirs {
		static final boolean WALLS = !ForeignMixins.isChanged(FlowingFluid.class, "damascium$simpleWalls");
		static final boolean WAYS = Stream
				.of("damascium$toTheSide", "damascium$down", ForeignMixins.name((Passing) FlowingFluid::canPassThrough),
						ForeignMixins.name((Spreading) FlowingFluid::canSpreadTo), ForeignMixins.name((Falling) FlowingFluid::isWaterHole))
				.noneMatch(method -> ForeignMixins.isChanged(FlowingFluid.class, method));
	}

	private FluidFlow() {}

	public static boolean areKnown(FlowingFluid fluid) {
		return Theirs.WAYS && KNOWN.contains(fluid.getClass());
	}

	/** What is between two blocks next to each other, if it can be seen at once. */
	public static Way between(BlockGetter level, BlockPos from, BlockState here, BlockPos to, BlockState there) {
		return Theirs.WALLS ? shapes(level, from, here, to, there) : Way.UNKNOWN;
	}

	static Way shapes(BlockGetter level, BlockPos from, BlockState here, BlockPos to, BlockState there) {
		var one = here.getCollisionShape(level, from);
		var other = there.getCollisionShape(level, to);
		if (one == Shapes.block() || other == Shapes.block()) {
			return Way.WALL;
		}
		return one.isEmpty() && other.isEmpty() ? Way.OPEN : Way.UNKNOWN;
	}
}
