package de.raindancer118.damascium.effects;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CeilingHangingSignBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.WallHangingSignBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;

/** Kinds of places that something comes from. */
enum Site {
	/** Leaves with air below. */
	LEAVES {
		@Override
		boolean mayBe(BlockState state) {
			return state.getBlock() instanceof LeavesBlock;
		}

		@Override
		boolean isGood(Level level, BlockState state, BlockPos.MutableBlockPos pos) {
			return isFree(level, pos, 0, -1, 0);
		}
	},
	/** The last block of a waterfall that is at least two blocks high. */
	WATERFALL {
		@Override
		boolean mayBe(BlockState state) {
			return isFalling(state);
		}

		@Override
		boolean isGood(Level level, BlockState state, BlockPos.MutableBlockPos pos) {
			if (isFalling(level.getBlockState(pos.move(0, -1, 0)))) {
				pos.move(0, 1, 0);
				return false;
			}
			boolean isHigh = level.getBlockState(pos.move(0, 2, 0)).getFluidState().is(FluidTags.WATER);
			pos.move(0, -1, 0);
			return isHigh;
		}
	},
	FIRE {
		@Override
		boolean mayBe(BlockState state) {
			return state.getBlock() instanceof BaseFireBlock || CampfireBlock.isLitCampfire(state);
		}

		@Override
		boolean isGood(Level level, BlockState state, BlockPos.MutableBlockPos pos) {
			return isFree(level, pos, 0, 1, 0);
		}
	},
	/** Still lava with air above. */
	LAVA {
		@Override
		boolean mayBe(BlockState state) {
			return state.getFluidState().is(FluidTags.LAVA) && state.getFluidState().isSource();
		}

		@Override
		boolean isGood(Level level, BlockState state, BlockPos.MutableBlockPos pos) {
			return isFree(level, pos, 0, 1, 0);
		}
	},
	/** Lights outside that insects come to. */
	LIGHT {
		private static final int BRIGHT = 12;

		@Override
		boolean mayBe(BlockState state) {
			return state.getLightEmission() >= BRIGHT && state.getFluidState().isEmpty() && !(state.getBlock() instanceof BaseFireBlock)
					&& !PORTAL.mayBe(state);
		}

		@Override
		boolean isGood(Level level, BlockState state, BlockPos.MutableBlockPos pos) {
			int y = pos.getY();
			// Glowstone itself is dark inside
			boolean isOutside = isUnderSky(level, pos.setY(y + 1)) || isUnderSky(level, pos.setY(y - 1));
			pos.setY(y);
			return isOutside;
		}
	},
	FLOWER {
		@Override
		boolean mayBe(BlockState state) {
			return state.is(BlockTags.FLOWERS) && !(state.getBlock() instanceof LeavesBlock);
		}

		@Override
		boolean isGood(Level level, BlockState state, BlockPos.MutableBlockPos pos) {
			return isUnderSky(level, pos);
		}
	},
	/** Plants that fireflies like. */
	GRASS {
		@Override
		boolean mayBe(BlockState state) {
			return state.is(Blocks.SHORT_GRASS) || state.is(Blocks.TALL_GRASS) || state.is(Blocks.FERN) || state.is(Blocks.LARGE_FERN)
					|| state.is(Blocks.SUGAR_CANE) || state.is(Blocks.LILY_PAD) || state.is(Blocks.SMALL_DRIPLEAF);
		}

		@Override
		boolean isGood(Level level, BlockState state, BlockPos.MutableBlockPos pos) {
			return isUnderSky(level, pos);
		}
	},
	/** Sand that the wind can reach. */
	SAND {
		@Override
		boolean mayBe(BlockState state) {
			return state.is(Blocks.SAND) || state.is(Blocks.RED_SAND);
		}

		@Override
		boolean isGood(Level level, BlockState state, BlockPos.MutableBlockPos pos) {
			int y = pos.getY();
			boolean isOutside = isFree(level, pos, 0, 1, 0) && isUnderSky(level, pos.move(0, 1, 0));
			pos.setY(y);
			return isOutside;
		}
	},
	/** Lanterns and signs that hang. */
	HANGING {
		@Override
		boolean mayBe(BlockState state) {
			return state.getBlock() instanceof LanternBlock && state.getValue(LanternBlock.HANGING)
					|| state.getBlock() instanceof CeilingHangingSignBlock || state.getBlock() instanceof WallHangingSignBlock;
		}

		@Override
		boolean isGood(Level level, BlockState state, BlockPos.MutableBlockPos pos) {
			return true;
		}
	},
	/** Ores with a side in the open. */
	ORE {
		@Override
		boolean mayBe(BlockState state) {
			return BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().endsWith("_ore");
		}

		@Override
		boolean isGood(Level level, BlockState state, BlockPos.MutableBlockPos pos) {
			for (var side : Direction.values()) {
				if (isFree(level, pos, side.getStepX(), side.getStepY(), side.getStepZ())) {
					return true;
				}
			}
			return false;
		}
	},
	PORTAL {
		@Override
		boolean mayBe(BlockState state) {
			return state.is(Blocks.NETHER_PORTAL) || state.is(Blocks.END_PORTAL) || state.is(Blocks.END_GATEWAY);
		}

		@Override
		boolean isGood(Level level, BlockState state, BlockPos.MutableBlockPos pos) {
			return true;
		}
	};

	static final Site[] ALL = values();
	static final int COUNT = ALL.length;
	/** Of the light of the sky. */
	private static final int OUTSIDE = 8;

	final int bit = 1 << ordinal();

	/** What the block alone says. */
	abstract boolean mayBe(BlockState state);

	/** What its surroundings say. The place may move meanwhile, but has to be back in the end. */
	abstract boolean isGood(Level level, BlockState state, BlockPos.MutableBlockPos pos);

	/** @return one bit for each kind that the block may be */
	static int of(BlockState state) {
		int kinds = 0;
		for (var site : ALL) {
			if (site.mayBe(state)) {
				kinds |= site.bit;
			}
		}
		return kinds;
	}

	static boolean isFalling(BlockState state) {
		var fluid = state.getFluidState();
		return fluid.is(FluidTags.WATER) && !fluid.isSource() && fluid.hasProperty(FlowingFluid.FALLING)
				&& fluid.getValue(FlowingFluid.FALLING);
	}

	private static boolean isFree(Level level, BlockPos.MutableBlockPos pos, int x, int y, int z) {
		boolean isFree = isOpen(level, pos.move(x, y, z));
		pos.move(-x, -y, -z);
		return isFree;
	}

	/** Whether something small can fly there. */
	static boolean isOpen(Level level, BlockPos pos) {
		var state = level.getBlockState(pos);
		return state.isAir() || state.getFluidState().isEmpty() && state.getCollisionShape(level, pos).isEmpty();
	}

	private static boolean isUnderSky(Level level, BlockPos pos) {
		return level.getBrightness(LightLayer.SKY, pos) >= OUTSIDE;
	}
}
