package de.raindancer118.damascium.preview;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.PinkPetalsBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

/** The trees of the {@link Scene}. Each belongs to a cell of a grid, so every chunk finds those that reach into it. */
final class SceneTrees {
	private static final int CELL = 6;
	/** How far a crown reaches over the edge of its cell. */
	private static final int REACH = 3;
	/** From there on fewer and fewer trees stand on the same area. */
	private static final int THINNER = 480;
	/** How wide the layers are, a spruce from the top and a cherry tree from the bottom. */
	private static final int[] SPRUCE = {0, 1, 1, 2, 1, 2, 1, 2, 2, 1};
	private static final int[] CHERRY = {3, 4, 4, 3, 2};
	private static final int PETALS = 30;

	private final Scene scene;

	SceneTrees(Scene scene) {
		this.scene = scene;
	}

	/** Plants what grows in this chunk or reaches into it. */
	void plant(SceneColumn column) {
		int fromX = column.x << 4;
		int fromZ = column.z << 4;
		for (int cellZ = Math.floorDiv(fromZ - REACH, CELL); cellZ <= Math.floorDiv(fromZ + 15 + REACH, CELL); cellZ++) {
			for (int cellX = Math.floorDiv(fromX - REACH, CELL); cellX <= Math.floorDiv(fromX + 15 + REACH, CELL); cellX++) {
				plant(column, cellX, cellZ);
			}
		}
	}

	private void plant(SceneColumn column, int cellX, int cellZ) {
		int hash = Scene.hash(cellX * 31 + 7, cellZ * 17 - 3);
		int x = cellX * CELL + (hash >> 8 & 3);
		int z = cellZ * CELL + (hash >> 10 & 3);
		if (!isWooded(x, z, hash & 255) || isInTheWay(x, z)) {
			return;
		}
		int ground = scene.ground(x, z);
		boolean isSteep = Math.abs(scene.ground(x + 1, z) - scene.ground(x - 1, z)) > 3;
		if (ground <= Scene.SEA + 1 || ground > scene.snowLine(x, z) + 14 || isSteep) {
			return;
		}
		int size = hash >> 12 & 3;
		if (ground > 92) {
			spruce(column, x, ground + 1, z, 7 + size);
		} else if ((hash >> 14 & 7) == 0) {
			crown(column, x, ground + 1, z, 5 + (size & 1), hash, Blocks.BIRCH_LOG, Blocks.BIRCH_LEAVES);
		} else {
			crown(column, x, ground + 1, z, 4 + Math.min(2, size), hash, Blocks.OAK_LOG, Blocks.OAK_LEAVES);
		}
	}

	/** @param dice from 0 to 255 */
	private boolean isWooded(int x, int z, int dice) {
		double wood = scene.wood(x, z);
		int most = wood > 0.2 ? 190 : wood > -0.1 ? 50 : 6;
		double part = Math.min(1, THINNER / Math.hypot(x, z));
		return dice < most * part * part;
	}

	/** Neither the camera nor the camp nor the view over the lake may be covered. */
	private static boolean isInTheWay(int x, int z) {
		double ahead = Scene.ahead(x, z);
		boolean isInView = ahead > 0 && ahead < 62 && Math.abs(Scene.right(x, z)) < 5 + 0.42 * ahead;
		return isInView || Math.hypot(x, z) < 14 || Scene.fromCamp(x, z) < 17;
	}

	/** Like Minecraft's small trees, whose crown has two wide and two narrow layers. */
	private static void crown(SceneColumn column, int x, int y, int z, int height, int hash, Block log, Block leaves) {
		for (int layer = 0; layer < 4; layer++) {
			int corners = layer == 0 ? 0 : hash >> 16 + 4 * layer;
			square(column, x, y + height - layer, z, layer < 2 ? 1 : 2, corners, leaves(leaves));
		}
		trunk(column, x, y, z, height, log);
	}

	private static void spruce(SceneColumn column, int x, int y, int z, int height) {
		for (int layer = 0; layer < Math.min(SPRUCE.length, height); layer++) {
			square(column, x, y + height - layer, z, SPRUCE[layer], 0, leaves(Blocks.SPRUCE_LEAVES));
		}
		trunk(column, x, y, z, height, Blocks.SPRUCE_LOG);
	}

	/** One with two crowns, and petals on the ground around it. */
	void cherry(SceneColumn column, int x, int z) {
		int y = scene.ground(x, z) + 1;
		trunk(column, x, y, z, 5, Blocks.CHERRY_LOG);
		var branch = Blocks.CHERRY_LOG.defaultBlockState();
		var level = branch.setValue(RotatedPillarBlock.AXIS, Direction.Axis.X);
		column.put(x + 1, y + 4, z, level);
		column.put(x + 2, y + 5, z, branch);
		column.put(x - 1, y + 3, z, level);
		column.put(x - 2, y + 4, z, branch);
		cherryCrown(column, x - 2, y + 4, z);
		cherryCrown(column, x + 2, y + 4, z);
		for (int i = 0; i < PETALS; i++) {
			int hash = Scene.hash(x + i, z - 40);
			int petalX = x + (hash & 7) - 4;
			int petalZ = z + (hash >> 3 & 7) - 4;
			int petalY = scene.ground(petalX, petalZ) + 1;
			if (petalY > Scene.SEA + 2) {
				column.add(petalX, petalY, petalZ,
						Blocks.PINK_PETALS.defaultBlockState().setValue(PinkPetalsBlock.AMOUNT, 1 + (hash >> 6 & 3))
								.setValue(PinkPetalsBlock.FACING, Direction.from2DDataValue(hash >> 8 & 3)));
			}
		}
	}

	private static void cherryCrown(SceneColumn column, int x, int y, int z) {
		for (int layer = 0; layer < CHERRY.length; layer++) {
			int radius = CHERRY[layer];
			for (int dz = -radius; dz <= radius; dz++) {
				for (int dx = -radius; dx <= radius; dx++) {
					// The lowest layer hangs down in some places
					boolean isThere = layer > 0 || (Scene.hash(x + dx, z + dz) & 3) == 0;
					if (isThere && dx * dx + dz * dz <= radius * radius + 1) {
						column.add(x + dx, y + layer, z + dz, leaves(Blocks.CHERRY_LEAVES));
					}
				}
			}
		}
	}

	private static BlockState leaves(Block leaves) {
		return leaves.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true).setValue(LeavesBlock.DISTANCE, 1);
	}

	private static void trunk(SceneColumn column, int x, int y, int z, int height, Block log) {
		for (int i = 0; i < height; i++) {
			column.put(x, y + i, z, log.defaultBlockState());
		}
	}

	/** @param corners which of the four are there, by bit */
	static void square(SceneColumn column, int x, int y, int z, int radius, int corners, BlockState state) {
		for (int dz = -radius; dz <= radius; dz++) {
			for (int dx = -radius; dx <= radius; dx++) {
				boolean isCorner = radius > 0 && Math.abs(dx) == radius && Math.abs(dz) == radius;
				if (!isCorner || (corners >> (dx > 0 ? 1 : 0) + (dz > 0 ? 2 : 0) & 1) != 0) {
					column.add(x + dx, y, z + dz, state);
				}
			}
		}
	}
}
