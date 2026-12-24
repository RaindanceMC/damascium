package de.raindancer118.damascium.preview;

import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;

/**
 * The land in the window next to the settings: a {@link Camp} by a lake, and mountains that rise higher the farther they are away, so that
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
	static final BlockPos FIRE = new BlockPos(x(20, -3), HUT_Y + 1, z(20, -3));
	/** As if somebody looked out of an upper floor. */
	static final double CAMERA_Y = HUT_Y + 11.6;

	/** Up to how many chunks away grass and flowers grow. */
	private static final int PLANTS = 12;
	private static final Block[] FLOWERS = {Blocks.OXEYE_DAISY, Blocks.CORNFLOWER, Blocks.POPPY, Blocks.DANDELION};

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

	private final SimplexNoise noise = new SimplexNoise(new LegacyRandomSource(20261224));
	private final SceneTrees trees = new SceneTrees(this);
	/** Null until somebody asks. */
	private CampLight campLight;

	synchronized CampLight campLight() {
		if (campLight == null) {
			campLight = new CampLight(this);
		}
		return campLight;
	}

	// Directions

	/** @return how far a place is in front of the camera, or behind it if negative */
	static double ahead(double x, double z) {
		return z * COS - x * SIN;
	}

	static double right(double x, double z) {
		return -x * COS - z * SIN;
	}

	/** @return the block that is so far in front of the camera and to the right of it */
	static int x(double ahead, double right) {
		return (int) Math.round(-ahead * SIN - right * COS);
	}

	static int z(double ahead, double right) {
		return (int) Math.round(ahead * COS - right * SIN);
	}

	/** @return about how many blocks it is to the middle of the camp */
	static double fromCamp(double x, double z) {
		return Math.hypot((ahead(x, z) - 24) / 13, (right(x, z) - 1) / 14) * 13;
	}

	// The shape of the land

	private double noise(double x, double z, double size) {
		return noise.getValue(x / size, z / size);
	}

	private static double smooth(double way) {
		double t = Math.clamp(way, 0, 1);
		return t * t * (3 - 2 * t);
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

	double wood(int x, int z) {
		return noise(x + 4000, z, 85);
	}

	double snowLine(int x, int z) {
		return 138 + 12 * noise(x, z + 2000, 60);
	}

	Kind kind(int x, int z) {
		return ground(x, z) > snowLine(x, z) ? Kind.SNOW : wood(x, z) > 0 ? Kind.FOREST : Kind.PLAINS;
	}

	/** @return always the same random number for this place */
	static int hash(int x, int z) {
		return (int) (Mth.getSeed(x, 0, z) >>> 20);
	}

	// Blocks

	SceneColumn column(int chunkX, int chunkZ) {
		var column = new SceneColumn(this, chunkX, chunkZ);
		int fromX = chunkX << 4;
		int fromZ = chunkZ << 4;
		// One more on each side, for the slope
		var heights = new int[18 * 18];
		int lowest = TOP;
		for (int i = 0; i < heights.length; i++) {
			heights[i] = ground(fromX + i % 18 - 1, fromZ + i / 18 - 1);
			lowest = Math.min(lowest, heights[i]);
		}
		// What is this far below the surface is stone
		int solid = lowest - 4 - BOTTOM >> 4;
		column.fill(solid);
		boolean grows = Math.max(Math.abs(chunkX), Math.abs(chunkZ)) <= PLANTS;
		for (int z = 0; z < 16; z++) {
			for (int x = 0; x < 16; x++) {
				int at = (z + 1) * 18 + x + 1;
				int slope = Math.max(Math.abs(heights[at - 1] - heights[at + 1]), Math.abs(heights[at - 18] - heights[at + 18]));
				boolean isMeadow = land(column, fromX + x, fromZ + z, BOTTOM + (solid << 4), heights[at], slope > 3);
				if (grows) {
					cover(column, fromX + x, fromZ + z, heights[at], isMeadow);
				}
			}
		}
		trees.plant(column);
		Camp.build(column, this, trees);
		column.shine();
		return column;
	}

	/** @return whether there is grass on top */
	private boolean land(SceneColumn column, int x, int z, int from, int height, boolean isSteep) {
		int hash = hash(x, z);
		Block top;
		Block below;
		boolean isSnowy = height > snowLine(x, z);
		if (isSteep && height > 84 || !isSnowy && height > 126 && (hash & 7) < height - 126) {
			top = (hash >> 4 & 7) == 0 ? Blocks.ANDESITE : Blocks.STONE;
			below = Blocks.STONE;
		} else if (isSnowy) {
			top = Blocks.SNOW_BLOCK;
			below = Blocks.SNOW_BLOCK;
		} else if (height <= SEA + 1) {
			top = height <= 56 ? Blocks.GRAVEL : Blocks.SAND;
			below = Blocks.SAND;
		} else {
			top = Blocks.GRASS_BLOCK;
			below = Blocks.DIRT;
		}
		for (int y = from; y <= height; y++) {
			column.put(x, y, z, (y == height ? top : y > height - 4 ? below : Blocks.STONE).defaultBlockState());
		}
		for (int y = height + 1; y <= SEA; y++) {
			column.put(x, y, z, Blocks.WATER.defaultBlockState());
		}
		return top == Blocks.GRASS_BLOCK;
	}

	private void cover(SceneColumn column, int x, int z, int height, boolean isMeadow) {
		int hash = hash(x, z);
		if (fromCamp(x, z) < 20 && isPath(x, z)) {
			column.put(x, height, z, Blocks.DIRT_PATH.defaultBlockState());
		} else if (height < SEA) {
			if (height < SEA - 1 && (hash & 7) == 0) {
				column.put(x, height + 1, z, Blocks.SEAGRASS.defaultBlockState());
			} else if (height > SEA - 4 && (hash & 31) == 1) {
				column.put(x, SEA + 1, z, Blocks.LILY_PAD.defaultBlockState());
			}
		} else if (isMeadow && !isTrodden(x, z)) {
			plant(column, x, height + 1, z, hash);
		}
	}

	private void plant(SceneColumn column, int x, int y, int z, int hash) {
		int dice = hash & 255;
		if (dice < 52) {
			column.put(x, y, z, Blocks.SHORT_GRASS.defaultBlockState());
		} else if (dice < 56) {
			column.put(x, y, z, Blocks.TALL_GRASS.defaultBlockState());
			column.put(x, y + 1, z, Blocks.TALL_GRASS.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER));
		} else if (dice < 72 && noise(x, z + 5000, 14) > 0.35) {
			column.put(x, y, z, FLOWERS[hash >> 8 & 3].defaultBlockState());
		}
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

	/** @return how far it is from the first point to the line between the other two */
	private static double fromLine(double x, double z, double fromX, double fromZ, double toX, double toZ) {
		double alongX = toX - fromX;
		double alongZ = toZ - fromZ;
		double part = Math.clamp(((x - fromX) * alongX + (z - fromZ) * alongZ) / (alongX * alongX + alongZ * alongZ), 0, 1);
		return Math.hypot(x - fromX - part * alongX, z - fromZ - part * alongZ);
	}
}
