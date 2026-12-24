package de.raindancer118.damascium.preview;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.StairsShape;

/** What somebody built in the {@link Scene}: an open hut, a fire in front of it, and a beacon on the other shore. */
final class Camp {
	private static final int X = Scene.HUT_X;
	private static final int Y = Scene.HUT_Y;
	private static final int Z = Scene.HUT_Z;
	/** From the middle of the hut to its walls. */
	private static final int WALL = 3;
	private static final int BEACON_X = Scene.x(118, -34);
	private static final int BEACON_Z = Scene.z(118, -34);
	private static final int CHERRY_X = Scene.x(33, -12);
	private static final int CHERRY_Z = Scene.z(33, -12);

	private final SceneColumn column;

	private Camp(SceneColumn column) {
		this.column = column;
	}

	/** Builds the part of everything that lies in this chunk. */
	static void build(SceneColumn column, Scene scene, SceneTrees trees) {
		var camp = new Camp(column);
		if (Math.abs((column.x << 4) - X) < 64 && Math.abs((column.z << 4) - Z) < 64) {
			camp.hut();
			camp.roof(Y + WALL + 1);
			camp.furniture();
			camp.fire();
			trees.cherry(column, CHERRY_X, CHERRY_Z);
		}
		if (BEACON_X + 1 >> 4 >= column.x && BEACON_X - 1 >> 4 <= column.x && BEACON_Z + 1 >> 4 >= column.z
				&& BEACON_Z - 1 >> 4 <= column.z) {
			camp.beacon(Math.max(Scene.SEA, scene.ground(BEACON_X, BEACON_Z)) + 1);
		}
	}

	/** A floor and four posts, with walls to the west and to the south. */
	private void hut() {
		for (int dz = -WALL; dz <= WALL; dz++) {
			for (int dx = -WALL; dx <= WALL; dx++) {
				put(X + dx, Y, Z + dz, Blocks.SPRUCE_PLANKS);
				boolean isPost = Math.abs(dx) == WALL && Math.abs(dz) == WALL;
				boolean isWall = dx == -WALL || dz == WALL;
				for (int up = 1; up <= WALL; up++) {
					if (isPost) {
						put(X + dx, Y + up, Z + dz, Blocks.STRIPPED_SPRUCE_LOG);
					} else if (isWall) {
						column.put(X + dx, Y + up, Z + dz, wall(dx, up, dz));
					}
				}
			}
		}
	}

	private static BlockState wall(int dx, int up, int dz) {
		if (up != 2 || dx != 0 && dz != 0) {
			return (up == 1 ? Blocks.COBBLESTONE : Blocks.SPRUCE_PLANKS).defaultBlockState();
		}
		boolean isAlongX = dz == WALL;
		return Blocks.GLASS_PANE.defaultBlockState().setValue(isAlongX ? CrossCollisionBlock.EAST : CrossCollisionBlock.NORTH, true)
				.setValue(isAlongX ? CrossCollisionBlock.WEST : CrossCollisionBlock.SOUTH, true);
	}

	/** Stairs from all four sides that meet in the middle. */
	private void roof(int y) {
		for (int step = 0; step <= WALL; step++) {
			int radius = WALL + 1 - step;
			for (int d = -radius; d <= radius; d++) {
				var northern = d == -radius ? StairsShape.OUTER_LEFT : d == radius ? StairsShape.OUTER_RIGHT : StairsShape.STRAIGHT;
				var southern = d == -radius ? StairsShape.OUTER_RIGHT : d == radius ? StairsShape.OUTER_LEFT : StairsShape.STRAIGHT;
				column.put(X + d, y + step, Z - radius, stairs(Direction.SOUTH, northern));
				column.put(X + d, y + step, Z + radius, stairs(Direction.NORTH, southern));
				if (Math.abs(d) != radius) {
					column.put(X - radius, y + step, Z + d, stairs(Direction.EAST, StairsShape.STRAIGHT));
					column.put(X + radius, y + step, Z + d, stairs(Direction.WEST, StairsShape.STRAIGHT));
				}
			}
		}
		put(X, y + WALL + 1, Z, Blocks.DARK_OAK_SLAB);
	}

	private static BlockState stairs(Direction upTo, StairsShape shape) {
		return Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, upTo).setValue(StairBlock.SHAPE, shape);
	}

	private void furniture() {
		put(X, Y + 4, Z, Blocks.SPRUCE_PLANKS);
		column.put(X, Y + 3, Z, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
		put(X - 2, Y + 1, Z - 1, Blocks.ENCHANTING_TABLE);
		put(X - 2, Y + 1, Z - 3, Blocks.BOOKSHELF);
		put(X - 2, Y + 2, Z - 3, Blocks.BOOKSHELF);
		column.put(X - 2, Y + 1, Z + 1, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.EAST));
		put(X - 2, Y + 1, Z + 2, Blocks.BARREL);
		put(X + 1, Y + 1, Z + 2, Blocks.CRAFTING_TABLE);
	}

	/** The hay below lets its smoke rise higher. The logs are to sit on. */
	private void fire() {
		int x = Scene.FIRE.getX();
		int y = Scene.FIRE.getY();
		int z = Scene.FIRE.getZ();
		put(x, y - 1, z, Blocks.HAY_BLOCK);
		column.put(x, y, z, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.SIGNAL_FIRE, true));
		var alongX = Blocks.STRIPPED_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X);
		column.put(x + 1, y, z + 3, alongX);
		column.put(x, y, z + 3, alongX);
		var alongZ = Blocks.STRIPPED_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z);
		column.put(x - 3, y, z, alongZ);
		column.put(x - 3, y, z - 1, alongZ);
	}

	private void beacon(int y) {
		SceneTrees.square(column, BEACON_X, y, BEACON_Z, 1, 15, Blocks.IRON_BLOCK.defaultBlockState());
		put(BEACON_X, y + 1, BEACON_Z, Blocks.BEACON);
	}

	private void put(int x, int y, int z, Block block) {
		column.put(x, y, z, block.defaultBlockState());
	}
}
