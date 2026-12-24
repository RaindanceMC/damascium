package de.raindancer118.damascium.preview;

import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;

/**
 * The land in the window next to the settings: a camp by a lake, and mountains that rise higher the farther they are away, so that
 * every render distance shows something new. It is calculated, always the same, and has no end.
 */
final class Scene {
	static final int BOTTOM = -64;
	static final int TOP = 320;
	static final int SEA = 62;
	/** To the west and a little south, so that the sun of the evening and the moon of the morning are in the picture. */
	static final float YAW = 72;
	static final float PITCH = 6;
	private static final double SIN = Math.sin(Math.toRadians(YAW));
	private static final double COS = Math.cos(Math.toRadians(YAW));
	static final int HUT_X = x(27, 5);
	static final int HUT_Y = 66;
	static final int HUT_Z = z(27, 5);
	/** As if somebody looked out of an upper floor */
	static final double CAMERA_Y = HUT_Y + 11.6;
	static final BlockPos FIRE = new BlockPos(x(20, -3), HUT_Y + 1, z(20, -3));

	private static final int SECTIONS = TOP - BOTTOM >> 4;
	private static final int CELL = 6;
	private static final int REACH = 3;
	/** Up to how many chunks away grass and flowers grow. */
	private static final int PLANTS = 12;
	/** From there on fewer and fewer trees stand on the same area. */
	private static final int THINNER = 480;
	private static final BlockState AIR = Blocks.AIR.defaultBlockState();
	private static final BlockState STONE = Blocks.STONE.defaultBlockState();
	/** For a section that is nothing but stone. */
	private static final BlockState[] SOLID = new BlockState[4096];
	private static final int[] SPRUCE = {0, 1, 1, 2, 1, 2, 1, 2, 2, 1};

	static {
		Arrays.fill(SOLID, STONE);
	}

	/** Around the camp light is spread like in the game. */
	private static final int LIT = 40;
	private static final int LIT_X = HUT_X - LIT / 2;
	private static final int LIT_Y = 58;
	private static final int LIT_Z = HUT_Z - LIT / 2;

	enum Kind {
		PLAINS, FOREST, SNOW
	}

	/**
	 * What a longer render distance adds, each beside the ones in front of it.
	 *
	 * @param ahead in blocks from the camera, just as the size
	 */
	private record Mountain(double ahead, double right, double top, double wide, double deep) {}

	private static final Mountain[] MOUNTAINS = {
		new Mountain(185, -98, 118, 80, 62),
		new Mountain(400, 215, 225, 170, 130),
		new Mountain(330, -90, 98, 90, 50),
		new Mountain(790, -265, 350, 270, 230),
		new Mountain(1700, 120, 420, 230, 190),
		new Mountain(1800, 330, 380, 230, 190),
		new Mountain(1800, -90, 360, 230, 190),
	};

	/** One chunk of it. */
	final class Column {
		final int x;
		final int z;
		/** By section, null for one full of air */
		private final BlockState[][] blocks = new BlockState[SECTIONS][];
		private final byte[][] sky = new byte[SECTIONS][];

		private Column(int x, int z) {
			this.x = x;
			this.z = z;
		}

		BlockState at(int x, int y, int z) {
			var section = blocks[y - BOTTOM >> 4];
			return section == null ? AIR : section[(y & 15) << 8 | z << 4 | x];
		}

		/** @return in the order of the game, null for nothing but air */
		BlockState[] blocks(int section) {
			return blocks[section];
		}

		boolean isSolid(int section) {
			return blocks[section] == SOLID;
		}

		int sky(int x, int y, int z) {
			int worldX = (this.x << 4) + x;
			int worldZ = (this.z << 4) + z;
			return isLitLikeInTheGame(worldX, y, worldZ) ? light()[0][litIndex(worldX, y, worldZ)] : plainSky(x, y, z);
		}

		private int plainSky(int x, int y, int z) {
			var section = sky[y - BOTTOM >> 4];
			return section == null ? blocks[y - BOTTOM >> 4] == SOLID ? 0 : 15 : section[(y & 15) << 8 | z << 4 | x];
		}

		int lamps(int x, int y, int z) {
			int worldX = (this.x << 4) + x;
			int worldZ = (this.z << 4) + z;
			return isLitLikeInTheGame(worldX, y, worldZ) ? light()[1][litIndex(worldX, y, worldZ)] : 0;
		}

		/** @return whether light has to be asked for block by block there */
		boolean isLit(int section) {
			return sky[section] != null;
		}

		boolean isInCamp(int section) {
			int y = BOTTOM + (section << 4);
			return y < LIT_Y + LIT && y + 16 > LIT_Y && (x << 4) < LIT_X + LIT && (x + 1 << 4) > LIT_X && (z << 4) < LIT_Z + LIT
					&& (z + 1 << 4) > LIT_Z;
		}

		Kind kind(int x, int z) {
			return Scene.this.kind((this.x << 4) + x, (this.z << 4) + z);
		}

		/** Coordinates of the world, whatever is in another chunk is left to that. */
		private void put(int worldX, int y, int worldZ, BlockState state, boolean overOthers) {
			if (worldX >> 4 != x || worldZ >> 4 != z || y < BOTTOM || y >= TOP) {
				return;
			}
			int section = y - BOTTOM >> 4;
			if (blocks[section] == null) {
				blocks[section] = new BlockState[4096];
				Arrays.fill(blocks[section], AIR);
			} else if (blocks[section] == SOLID) {
				blocks[section] = SOLID.clone();
			}
			int index = (y & 15) << 8 | (worldZ & 15) << 4 | worldX & 15;
			if (overOthers || !blocks[section][index].isSolid()) {
				blocks[section][index] = state;
			}
		}

		private void shine() {
			var levels = new int[256];
			Arrays.fill(levels, 15);
			boolean isOpen = true;
			for (int section = SECTIONS - 1; section >= 0; section--) {
				if (blocks[section] == SOLID || blocks[section] == null && isOpen) {
					continue;
				}
				isOpen = false;
				var light = sky[section] = new byte[4096];
				for (int i = 4095; i >= 0; i--) {
					var state = blocks[section] == null ? AIR : blocks[section][i];
					levels[i & 255] = state.isAir() ? levels[i & 255]
							: blocksLight(state) ? 0
									: Math.max(0, levels[i & 255] - state.getLightBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
					light[i] = (byte) levels[i & 255];
				}
			}
		}
	}

	private final SimplexNoise noise = new SimplexNoise(new LegacyRandomSource(20261224));
	private byte[][] light;

	private double noise(double x, double z, double size) {
		return noise.getValue(x / size, z / size);
	}

	private static double smooth(double way) {
		double t = Math.clamp(way, 0, 1);
		return t * t * (3 - 2 * t);
	}

	static double ahead(double x, double z) {
		return z * COS - x * SIN;
	}

	static double right(double x, double z) {
		return -x * COS - z * SIN;
	}

	static int x(double ahead, double right) {
		return (int) Math.round(-ahead * SIN - right * COS);
	}

	static int z(double ahead, double right) {
		return (int) Math.round(ahead * COS - right * SIN);
	}

	private static double fromCamp(double x, double z) {
		return Math.hypot((ahead(x, z) - 24) / 13, (right(x, z) - 1) / 14) * 13;
	}

	private static double fromLine(double x, double z, double fromX, double fromZ, double toX, double toZ) {
		double alongX = toX - fromX;
		double alongZ = toZ - fromZ;
		double part = Math.clamp(((x - fromX) * alongX + (z - fromZ) * alongZ) / (alongX * alongX + alongZ * alongZ), 0, 1);
		return Math.hypot(x - fromX - part * alongX, z - fromZ - part * alongZ);
	}

	/** From the hut to the fire, and out of the picture. */
	private boolean isPath(int x, int z) {
		double way = Math.min(fromLine(x, z, HUT_X + 4, HUT_Z, FIRE.getX(), FIRE.getZ()),
				fromLine(x, z, HUT_X + 6, HUT_Z, x(9, 8), z(9, 8)));
		return way + 0.5 * noise(x, z, 3) < 1.1 && x > HUT_X + 3;
	}

	private static boolean isTrodden(int x, int z) {
		return Math.hypot(x - FIRE.getX(), z - FIRE.getZ()) < 3.6 || Math.max(Math.abs(x - HUT_X), Math.abs(z - HUT_Z)) < 5;
	}

	/** @return the height of the uppermost block that is neither plant nor water */
	int ground(int x, int z) {
		double far = Math.hypot(x, z);
		double ahead = ahead(x, z);
		double right = right(x, z);
		double height = 66.7 + 1.8 * noise(x, z, 61) + 0.8 * noise(x + 700, z, 19)
				+ 5 * smooth((far - 130) / 200) * noise(x + 50, z + 50, 140);
		double up = 0;
		for (var mountain : MOUNTAINS) {
			up = Math.max(up, height(mountain, x, z, ahead, right));
		}
		height += up;
		double lake = Math.hypot((right + 6) / 46, (ahead - 79) / 28) + 0.12 * noise(x, z + 300, 23);
		height -= 13 * smooth(1.35 - lake);
		double bank = Math.abs(right - 0.09 * ahead - 30 * Math.sin(ahead / 95)) / (6 + ahead / 60);
		height = Mth.lerp(smooth(1.7 - bank) * smooth((ahead - 85) / 30) * smooth((1300 - ahead) / 200), height, SEA - 3);
		return Mth.floor(Mth.lerp(smooth((20 - fromCamp(x, z)) / 7), Math.min(height, TOP - 26), HUT_Y + 0.5));
	}

	private double height(Mountain mountain, int x, int z, double ahead, double right) {
		double size = mountain.wide * 0.62;
		double aside = (right - mountain.right) / mountain.wide;
		double behind = (ahead - mountain.ahead) / mountain.deep;
		if (aside * aside + behind * behind > 1.7) {
			return 0;
		}
		double outline = Math.hypot(aside, behind) + 0.16 * noise(x + mountain.top, z, size * 0.9);
		double ridge = 1 - Math.abs(0.72 * noise(x - 900, z + mountain.ahead, size) + 0.28 * noise(x, z - 900, size / 2.6));
		double slope = Math.max(0, 1 - outline);
		return (mountain.top - 66) * slope * (0.4 + 0.6 * ridge * ridge) + Math.min(1, slope * 5) * 4 * noise(x + 50, z + 50, 34);
	}

	private double wood(int x, int z) {
		return noise(x + 4000, z, 85);
	}

	private double snowLine(int x, int z) {
		return 138 + 12 * noise(x, z + 2000, 60);
	}

	Kind kind(int x, int z) {
		return ground(x, z) > snowLine(x, z) ? Kind.SNOW : wood(x, z) > 0 ? Kind.FOREST : Kind.PLAINS;
	}

	private static int hash(int x, int z) {
		return (int) (Mth.getSeed(x, 0, z) >>> 20);
	}

	Column column(int chunkX, int chunkZ) {
		var column = new Column(chunkX, chunkZ);
		int fromX = chunkX << 4;
		int fromZ = chunkZ << 4;
		var heights = new int[18 * 18];
		int lowest = TOP;
		for (int i = 0; i < heights.length; i++) {
			heights[i] = ground(fromX + i % 18 - 1, fromZ + i / 18 - 1);
			lowest = Math.min(lowest, heights[i]);
		}
		// What is this far below the surface is stone
		int firm = lowest - 4 - BOTTOM >> 4;
		Arrays.fill(column.blocks, 0, firm, SOLID);
		boolean grows = Math.max(Math.abs(chunkX), Math.abs(chunkZ)) <= PLANTS;
		for (int z = 0; z < 16; z++) {
			for (int x = 0; x < 16; x++) {
				int at = (z + 1) * 18 + x + 1;
				int height = heights[at];
				boolean isSteep = height > 84
						&& Math.max(Math.abs(heights[at - 1] - heights[at + 1]), Math.abs(heights[at - 18] - heights[at + 18])) > 3;
				land(column, fromX + x, fromZ + z, BOTTOM + (firm << 4), height, isSteep, grows);
			}
		}
		for (int cellZ = Math.floorDiv(fromZ - REACH, CELL); cellZ <= Math.floorDiv(fromZ + 15 + REACH, CELL); cellZ++) {
			for (int cellX = Math.floorDiv(fromX - REACH, CELL); cellX <= Math.floorDiv(fromX + 15 + REACH, CELL); cellX++) {
				perhapsTree(column, cellX, cellZ);
			}
		}
		if (Math.abs(fromX - HUT_X) < 64 && Math.abs(fromZ - HUT_Z) < 64) {
			camp(column);
		}
		beacon(column);
		column.shine();
		return column;
	}

	private void land(Column column, int x, int z, int from, int height, boolean isSteep, boolean grows) {
		int hash = hash(x, z);
		boolean isSnowy = height > snowLine(x, z);
		boolean isBare = isSteep || !isSnowy && height > 126 && (hash & 7) < height - 126;
		var top = isBare ? (hash >> 4 & 7) == 0 ? Blocks.ANDESITE : Blocks.STONE
				: isSnowy ? Blocks.SNOW_BLOCK : height <= 56 ? Blocks.GRAVEL : height <= SEA + 1 ? Blocks.SAND : Blocks.GRASS_BLOCK;
		var below = isBare ? Blocks.STONE : isSnowy ? Blocks.SNOW_BLOCK : height <= SEA + 1 ? Blocks.SAND : Blocks.DIRT;
		for (int y = from; y <= height; y++) {
			column.put(x, y, z, y == height ? top.defaultBlockState() : y > height - 4 ? below.defaultBlockState() : STONE, true);
		}
		for (int y = height + 1; y <= SEA; y++) {
			column.put(x, y, z, Blocks.WATER.defaultBlockState(), true);
		}
		if (!grows) {
			return;
		}
		if (fromCamp(x, z) < 20 && isPath(x, z)) {
			column.put(x, height, z, Blocks.DIRT_PATH.defaultBlockState(), true);
			return;
		}
		if (height < SEA) {
			if (height < SEA - 1 && (hash & 7) == 0) {
				column.put(x, height + 1, z, Blocks.SEAGRASS.defaultBlockState(), true);
			} else if (height > SEA - 4 && (hash & 31) == 1) {
				column.put(x, SEA + 1, z, Blocks.LILY_PAD.defaultBlockState(), true);
			}
		} else if (top == Blocks.GRASS_BLOCK && !isTrodden(x, z)) {
			plant(column, x, height + 1, z, hash);
		}
	}

	private void plant(Column column, int x, int y, int z, int hash) {
		int dice = hash & 255;
		if (dice < 52) {
			column.put(x, y, z, Blocks.SHORT_GRASS.defaultBlockState(), true);
		} else if (dice < 56) {
			column.put(x, y, z, Blocks.TALL_GRASS.defaultBlockState(), true);
			column.put(x, y + 1, z, Blocks.TALL_GRASS.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER), true);
		} else if (dice < 72 && noise(x, z + 5000, 14) > 0.35) {
			var flowers = new Block[] {Blocks.OXEYE_DAISY, Blocks.CORNFLOWER, Blocks.POPPY, Blocks.DANDELION};
			column.put(x, y, z, flowers[hash >> 8 & 3].defaultBlockState(), true);
		}
	}

	private void perhapsTree(Column column, int cellX, int cellZ) {
		int hash = hash(cellX * 31 + 7, cellZ * 17 - 3);
		int x = cellX * CELL + (hash >> 8 & 3);
		int z = cellZ * CELL + (hash >> 10 & 3);
		double wood = wood(x, z);
		double far = Math.hypot(x, z);
		double part = Math.min(1, THINNER / far);
		if ((hash & 255) >= (wood > 0.2 ? 190 : wood > -0.1 ? 50 : 6) * part * part || far < 14 || fromCamp(x, z) < 17) {
			return;
		}
		double ahead = ahead(x, z);
		if (ahead > 0 && ahead < 62 && Math.abs(right(x, z)) < 5 + 0.42 * ahead) {
			// The view over the lake
			return;
		}
		int ground = ground(x, z);
		if (ground <= SEA + 1 || ground > snowLine(x, z) + 14 || Math.abs(ground(x + 1, z) - ground(x - 1, z)) > 3) {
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

	private static BlockState leaves(Block leaves) {
		return leaves.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true).setValue(LeavesBlock.DISTANCE, 1);
	}

	/** Like Minecraft's small trees, whose crown has two wide and two narrow layers. */
	private static void crown(Column column, int x, int y, int z, int height, int hash, Block log, Block leaves) {
		for (int layer = 0; layer < 4; layer++) {
			ring(column, x, y + height - layer, z, layer < 2 ? 1 : 2, layer == 0 ? 0 : hash >> 16 + 4 * layer, leaves(leaves));
		}
		trunk(column, x, y, z, height, log);
	}

	private static void trunk(Column column, int x, int y, int z, int height, Block log) {
		for (int i = 0; i < height; i++) {
			column.put(x, y + i, z, log.defaultBlockState(), true);
		}
	}

	private static void spruce(Column column, int x, int y, int z, int height) {
		for (int layer = 0; layer < Math.min(SPRUCE.length, height); layer++) {
			ring(column, x, y + height - layer, z, SPRUCE[layer], 0, leaves(Blocks.SPRUCE_LEAVES));
		}
		trunk(column, x, y, z, height, Blocks.SPRUCE_LOG);
	}

	/** @param corners which of the four are there, by bit */
	private static void ring(Column column, int x, int y, int z, int radius, int corners, BlockState state) {
		for (int dz = -radius; dz <= radius; dz++) {
			for (int dx = -radius; dx <= radius; dx++) {
				boolean isCorner = radius > 0 && Math.abs(dx) == radius && Math.abs(dz) == radius;
				if (!isCorner || (corners >> (dx > 0 ? 1 : 0) + (dz > 0 ? 2 : 0) & 1) != 0) {
					column.put(x + dx, y, z + dz, state, false);
				}
			}
		}
	}

	/** An open hut with a fire in front of it, a cherry tree and a beacon on the other shore. */
	private void camp(Column column) {
		int y = HUT_Y;
		var planks = Blocks.SPRUCE_PLANKS.defaultBlockState();
		for (int dz = -3; dz <= 3; dz++) {
			for (int dx = -3; dx <= 3; dx++) {
				column.put(HUT_X + dx, y, HUT_Z + dz, planks, true);
				boolean isPost = Math.abs(dx) == 3 && Math.abs(dz) == 3;
				boolean isWall = dx == -3 || dz == 3;
				for (int up = 1; up <= 3; up++) {
					var wall = up == 2 && (dz == 0 || dx == 0) ? Blocks.GLASS_PANE.defaultBlockState()
							: up == 1 ? Blocks.COBBLESTONE.defaultBlockState() : planks;
					if (isPost) {
						column.put(HUT_X + dx, y + up, HUT_Z + dz, Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState(), true);
					} else if (isWall) {
						column.put(HUT_X + dx, y + up, HUT_Z + dz, up == 2 ? connected(wall, dz == 3) : wall, true);
					}
				}
			}
		}
		roof(column, y + 4);
		column.put(HUT_X, y + 4, HUT_Z, planks, true);
		column.put(HUT_X, y + 3, HUT_Z, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), true);
		column.put(HUT_X - 2, y + 1, HUT_Z - 1, Blocks.ENCHANTING_TABLE.defaultBlockState(), true);
		column.put(HUT_X - 2, y + 1, HUT_Z - 3, Blocks.BOOKSHELF.defaultBlockState(), true);
		column.put(HUT_X - 2, y + 2, HUT_Z - 3, Blocks.BOOKSHELF.defaultBlockState(), true);
		column.put(HUT_X - 2, y + 1, HUT_Z + 1, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.EAST), true);
		column.put(HUT_X - 2, y + 1, HUT_Z + 2, Blocks.BARREL.defaultBlockState(), true);
		column.put(HUT_X + 1, y + 1, HUT_Z + 2, Blocks.CRAFTING_TABLE.defaultBlockState(), true);

		column.put(FIRE.getX(), FIRE.getY() - 1, FIRE.getZ(), Blocks.HAY_BLOCK.defaultBlockState(), true);
		column.put(FIRE.getX(), FIRE.getY(), FIRE.getZ(), Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.SIGNAL_FIRE, true),
				true);
		var log = Blocks.STRIPPED_OAK_LOG.defaultBlockState();
		column.put(FIRE.getX() + 1, y + 1, FIRE.getZ() + 3, log.setValue(RotatedPillarBlock.AXIS, Direction.Axis.X), true);
		column.put(FIRE.getX(), y + 1, FIRE.getZ() + 3, log.setValue(RotatedPillarBlock.AXIS, Direction.Axis.X), true);
		column.put(FIRE.getX() - 3, y + 1, FIRE.getZ(), log.setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z), true);
		column.put(FIRE.getX() - 3, y + 1, FIRE.getZ() - 1, log.setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z), true);

		cherry(column, x(33, -12), z(33, -12));
	}

	private void beacon(Column column) {
		int beaconX = x(118, -34);
		int beaconZ = z(118, -34);
		if (beaconX + 1 >> 4 < column.x || beaconX - 1 >> 4 > column.x || beaconZ + 1 >> 4 < column.z || beaconZ - 1 >> 4 > column.z) {
			return;
		}
		int beaconY = Math.max(SEA, ground(beaconX, beaconZ)) + 1;
		ring(column, beaconX, beaconY, beaconZ, 1, 15, Blocks.IRON_BLOCK.defaultBlockState());
		column.put(beaconX, beaconY + 1, beaconZ, Blocks.BEACON.defaultBlockState(), true);
	}

	private static BlockState connected(BlockState state, boolean alongX) {
		if (!state.is(Blocks.GLASS_PANE)) {
			return state;
		}
		var first = alongX ? net.minecraft.world.level.block.CrossCollisionBlock.EAST
				: net.minecraft.world.level.block.CrossCollisionBlock.NORTH;
		var second = alongX ? net.minecraft.world.level.block.CrossCollisionBlock.WEST
				: net.minecraft.world.level.block.CrossCollisionBlock.SOUTH;
		return state.setValue(first, true).setValue(second, true);
	}

	private static void roof(Column column, int y) {
		var stairs = Blocks.DARK_OAK_STAIRS.defaultBlockState();
		for (int step = 0; step < 4; step++) {
			int radius = 4 - step;
			for (int d = -radius; d <= radius; d++) {
				boolean isCorner = Math.abs(d) == radius;
				var shape = !isCorner ? StairsShape.STRAIGHT : null;
				// Facing up to the middle
				column.put(HUT_X + d, y + step, HUT_Z - radius, stairs.setValue(StairBlock.FACING, Direction.SOUTH)
						.setValue(StairBlock.SHAPE, shape != null ? shape : d < 0 ? StairsShape.OUTER_LEFT : StairsShape.OUTER_RIGHT),
						true);
				column.put(HUT_X + d, y + step, HUT_Z + radius, stairs.setValue(StairBlock.FACING, Direction.NORTH)
						.setValue(StairBlock.SHAPE, shape != null ? shape : d > 0 ? StairsShape.OUTER_LEFT : StairsShape.OUTER_RIGHT),
						true);
				if (!isCorner) {
					column.put(HUT_X - radius, y + step, HUT_Z + d, stairs.setValue(StairBlock.FACING, Direction.EAST), true);
					column.put(HUT_X + radius, y + step, HUT_Z + d, stairs.setValue(StairBlock.FACING, Direction.WEST), true);
				}
			}
		}
		column.put(HUT_X, y + 4, HUT_Z, Blocks.DARK_OAK_SLAB.defaultBlockState(), true);
	}

	private void cherry(Column column, int x, int z) {
		int y = ground(x, z) + 1;
		trunk(column, x, y, z, 5, Blocks.CHERRY_LOG);
		var branch = Blocks.CHERRY_LOG.defaultBlockState();
		column.put(x + 1, y + 4, z, branch.setValue(RotatedPillarBlock.AXIS, Direction.Axis.X), true);
		column.put(x + 2, y + 5, z, branch, true);
		column.put(x - 1, y + 3, z, branch.setValue(RotatedPillarBlock.AXIS, Direction.Axis.X), true);
		column.put(x - 2, y + 4, z, branch, true);
		int[] radii = {3, 4, 4, 3, 2};
		for (int side = -1; side <= 1; side += 2) {
			int middle = x + 2 * side;
			for (int layer = 0; layer < radii.length; layer++) {
				int radius = radii[layer];
				for (int dz = -radius; dz <= radius; dz++) {
					for (int dx = -radius; dx <= radius; dx++) {
						// The lowest one hangs down in some places
						boolean isThere = dx * dx + dz * dz <= radius * radius + 1 && (layer > 0 || (hash(middle + dx, z + dz) & 3) == 0);
						if (isThere) {
							column.put(middle + dx, y + 4 + layer, z + dz, leaves(Blocks.CHERRY_LEAVES), false);
						}
					}
				}
			}
		}
		for (int i = 0; i < 30; i++) {
			int hash = hash(x + i, z - 40);
			int petalX = x + (hash & 7) - 4;
			int petalZ = z + (hash >> 3 & 7) - 4;
			int petalY = ground(petalX, petalZ) + 1;
			if (petalY > SEA + 2) {
				column.put(petalX, petalY, petalZ,
						Blocks.PINK_PETALS.defaultBlockState()
								.setValue(net.minecraft.world.level.block.PinkPetalsBlock.AMOUNT, 1 + (hash >> 6 & 3))
								.setValue(net.minecraft.world.level.block.PinkPetalsBlock.FACING, Direction.from2DDataValue(hash >> 8 & 3)),
						false);
			}
		}
	}

	private static boolean blocksLight(BlockState state) {
		return state.getBlock() instanceof StairBlock || state.getBlock() instanceof SlabBlock
				|| state.getLightBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) >= 15;
	}

	private static boolean isLitLikeInTheGame(int x, int y, int z) {
		return x >= LIT_X && x < LIT_X + LIT && y >= LIT_Y && y < LIT_Y + LIT && z >= LIT_Z && z < LIT_Z + LIT;
	}

	private static int litIndex(int x, int y, int z) {
		return ((y - LIT_Y) * LIT + z - LIT_Z) * LIT + x - LIT_X;
	}

	/** @return from the sky and from lamps */
	private synchronized byte[][] light() {
		if (light != null) {
			return light;
		}
		int chunks = (LIT_X + LIT - 1 >> 4) - (LIT_X >> 4) + 1;
		var columns = new Column[chunks * ((LIT_Z + LIT - 1 >> 4) - (LIT_Z >> 4) + 1)];
		for (int i = 0; i < columns.length; i++) {
			columns[i] = column((LIT_X >> 4) + i % chunks, (LIT_Z >> 4) + i / chunks);
		}
		var sky = new byte[LIT * LIT * LIT];
		var lamps = new byte[sky.length];
		var isBlocked = new boolean[sky.length];
		for (int y = LIT_Y; y < LIT_Y + LIT; y++) {
			for (int z = LIT_Z; z < LIT_Z + LIT; z++) {
				for (int x = LIT_X; x < LIT_X + LIT; x++) {
					var column = columns[((z >> 4) - (LIT_Z >> 4)) * chunks + (x >> 4) - (LIT_X >> 4)];
					int index = litIndex(x, y, z);
					var state = column.at(x & 15, y, z & 15);
					sky[index] = (byte) column.plainSky(x & 15, y, z & 15);
					lamps[index] = (byte) state.getLightEmission();
					isBlocked[index] = blocksLight(state);
				}
			}
		}
		spread(sky, isBlocked);
		spread(lamps, isBlocked);
		return light = new byte[][] {sky, lamps};
	}

	private static void spread(byte[] light, boolean[] isBlocked) {
		int[] steps = {1, -1, LIT, -LIT, LIT * LIT, -LIT * LIT};
		for (int level = 15; level > 1; level--) {
			for (int index = 0; index < light.length; index++) {
				if (light[index] != level) {
					continue;
				}
				int x = index % LIT;
				int z = index / LIT % LIT;
				int y = index / (LIT * LIT);
				boolean[] isInside = {x < LIT - 1, x > 0, z < LIT - 1, z > 0, y < LIT - 1, y > 0};
				for (int side = 0; side < 6; side++) {
					if (isInside[side] && !isBlocked[index + steps[side]] && light[index + steps[side]] < level - 1) {
						light[index + steps[side]] = (byte) (level - 1);
					}
				}
			}
		}
	}
}
