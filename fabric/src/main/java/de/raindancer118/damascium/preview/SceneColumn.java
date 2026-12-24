package de.raindancer118.damascium.preview;

import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

/** One chunk of the {@link Scene}, with the light in it. */
final class SceneColumn {
	private static final int SECTIONS = Scene.TOP - Scene.BOTTOM >> 4;
	private static final BlockState AIR = Blocks.AIR.defaultBlockState();
	/** For a section that is nothing but stone. */
	private static final BlockState[] SOLID = new BlockState[4096];

	static {
		Arrays.fill(SOLID, Blocks.STONE.defaultBlockState());
	}

	private final Scene scene;
	final int x;
	final int z;
	/** By section and in the order of the game, null for one full of air. */
	private final BlockState[][] blocks = new BlockState[SECTIONS][];
	/** Null where all of the section is as bright as the sky or dark. */
	private final byte[][] sky = new byte[SECTIONS][];

	SceneColumn(Scene scene, int x, int z) {
		this.scene = scene;
		this.x = x;
		this.z = z;
	}

	/** @param sections how many from the bottom on are nothing but stone */
	void fill(int sections) {
		Arrays.fill(blocks, 0, sections, SOLID);
	}

	BlockState at(int x, int y, int z) {
		var section = blocks[y - Scene.BOTTOM >> 4];
		return section == null ? AIR : section[index(x, y, z)];
	}

	private static int index(int x, int y, int z) {
		return (y & 15) << 8 | (z & 15) << 4 | x & 15;
	}

	/** @return in the order of the game, null for nothing but air */
	BlockState[] blocks(int section) {
		return blocks[section];
	}

	boolean isSolid(int section) {
		return blocks[section] == SOLID;
	}

	Scene.Kind kind(int x, int z) {
		return scene.kind((this.x << 4) + x, (this.z << 4) + z);
	}

	/** Places a block unless there is one. Whatever is in another chunk is left to that. */
	void add(int worldX, int y, int worldZ, BlockState state) {
		put(worldX, y, worldZ, state, false);
	}

	/** Places a block, whatever is there. */
	void put(int worldX, int y, int worldZ, BlockState state) {
		put(worldX, y, worldZ, state, true);
	}

	private void put(int worldX, int y, int worldZ, BlockState state, boolean overOthers) {
		if (worldX >> 4 != x || worldZ >> 4 != z || y < Scene.BOTTOM || y >= Scene.TOP) {
			return;
		}
		int section = y - Scene.BOTTOM >> 4;
		if (blocks[section] == null) {
			blocks[section] = new BlockState[4096];
			Arrays.fill(blocks[section], AIR);
		} else if (blocks[section] == SOLID) {
			blocks[section] = SOLID.clone();
		}
		int index = index(worldX, y, worldZ);
		if (overOthers || !blocks[section][index].isSolid()) {
			blocks[section][index] = state;
		}
	}

	int sky(int x, int y, int z) {
		int worldX = (this.x << 4) + x;
		int worldZ = (this.z << 4) + z;
		return CampLight.contains(worldX, y, worldZ) ? scene.campLight().sky(worldX, y, worldZ) : skyFromAbove(x, y, z);
	}

	/** @return the light that comes straight down, without what spreads to the sides */
	int skyFromAbove(int x, int y, int z) {
		int section = y - Scene.BOTTOM >> 4;
		return sky[section] != null ? sky[section][index(x, y, z)] : isSolid(section) ? 0 : 15;
	}

	int lamps(int x, int y, int z) {
		int worldX = (this.x << 4) + x;
		int worldZ = (this.z << 4) + z;
		return CampLight.contains(worldX, y, worldZ) ? scene.campLight().lamps(worldX, y, worldZ) : 0;
	}

	/** @return whether light has to be asked for block by block there */
	boolean isLit(int section) {
		return sky[section] != null;
	}

	boolean isInCamp(int section) {
		return CampLight.touches(x, Scene.BOTTOM + (section << 4), z);
	}

	/** Lets the sky shine down once all blocks are there. */
	void shine() {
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
				levels[i & 255] = below(state, levels[i & 255]);
				light[i] = (byte) levels[i & 255];
			}
		}
	}

	private static int below(BlockState state, int light) {
		if (state.isAir()) {
			return light;
		}
		return blocksLight(state) ? 0 : Math.max(0, light - state.getLightBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
	}

	static boolean blocksLight(BlockState state) {
		return state.getBlock() instanceof StairBlock || state.getBlock() instanceof SlabBlock
				|| state.getLightBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) >= 15;
	}
}
