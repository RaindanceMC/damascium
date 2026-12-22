package de.raindancer118.damascium.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Cursor3D;
import net.minecraft.world.level.BlockCollisions;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.phys.AABB;

/**
 * Moves the cursor of {@link BlockCollisions} over the blocks around a box in Minecraft's order, but only stops where a
 * collision is possible. See docs/proof/world.md, theorem 3. Taking a whole section at a time is an idea of Lithium
 * (LGPL-3.0, CaffeineMC).
 */
public final class Sweep {
	private static final int NOTHING = 0;
	private static final int ANYTHING = -1;

	private final CollisionGetter blocks;
	private final Cursor3D cursor;
	private final AABB box;
	/** Next place to look at, counted from the corner of the cursor. */
	private int x;
	private int y;
	private int z;
	private int sectionX;
	private int sectionY;
	private int sectionZ;
	private boolean found;
	private BlockGetter chunk;
	/** Null if there is none, or if only Minecraft knows what is there. */
	private LevelChunkSection section;
	private int kinds;
	/** The block the cursor stands at. Null if only Minecraft knows it. */
	private BlockState state;
	private boolean atCube;

	public Sweep(CollisionGetter blocks, Cursor3D cursor, AABB box) {
		this.blocks = blocks;
		this.cursor = cursor;
		this.box = box;
	}

	/** @return false at the end, true if the cursor stands at a block that may collide */
	public boolean advance() {
		var cursor = this.cursor;
		int width = cursor.width, height = cursor.height, depth = cursor.depth;
		int x = this.x, y = this.y, z = this.z;
		for (; z < depth; z++, y = 0) {
			int blockZ = cursor.originZ + z;
			for (; y < height; y++, x = 0) {
				int blockY = cursor.originY + y;
				int edges = (y == 0 || y == height - 1 ? 1 : 0) + (z == 0 || z == depth - 1 ? 1 : 0);
				while (x < width) {
					int blockX = cursor.originX + x;
					if (!found || blockX >> 4 != sectionX || blockY >> 4 != sectionY || blockZ >> 4 != sectionZ) {
						find(blockX >> 4, blockY >> 4, blockZ >> 4);
					}
					int needed = needed(x == 0 || x == width - 1 ? edges + 1 : edges);
					if ((kinds & needed) != 0 && mayCollide(needed, blockX, blockY, blockZ)) {
						cursor.x = x;
						cursor.y = y;
						cursor.z = z;
						this.x = x + 1;
						this.y = y;
						this.z = z;
						return true;
					}
					// Beyond the first block of a row, the whole rest of it up to the last block is alike
					x += x > 0 && (kinds & needed) == 0 ? Math.max(1, Math.min(16 - (blockX & 15), width - 1 - x)) : 1;
				}
			}
		}
		this.z = depth;
		return false;
	}

	/** Outside the box itself only blocks count that are larger than one block. */
	private static int needed(int edges) {
		return switch (edges) {
			case 0 -> Kinds.HARD;
			case 1 -> Kinds.LARGE;
			case 2 -> Kinds.PISTON;
			default -> NOTHING;
		};
	}

	private boolean mayCollide(int needed, int x, int y, int z) {
		if (section == null) {
			state = null;
			atCube = false;
			return true;
		}
		state = section.getBlockState(x & 15, y & 15, z & 15);
		int kinds = Kinds.of(state);
		atCube = (kinds & Kinds.CUBE) != 0;
		return (kinds & needed) != 0 && (!atCube || box.intersects(x, y, z, x + 1.0, y + 1.0, z + 1.0));
	}

	/** @return true if the cursor stands at a full block that touches the box */
	boolean isAtCube() {
		return atCube;
	}

	BlockState state(BlockPos pos) {
		return state != null ? state : chunk.getBlockState(pos);
	}

	private void find(int x, int y, int z) {
		if (!found || x != sectionX || z != sectionZ) {
			chunk = blocks.getChunkForCollisions(x, z);
		}
		found = true;
		sectionX = x;
		sectionY = y;
		sectionZ = z;
		section = null;
		LevelChunkSection[] sections;
		int bottom;
		if (chunk == null) {
			kinds = NOTHING;
			return;
		} else if (chunk.getClass() == LevelChunk.class && !((LevelChunk) chunk).getLevel().isDebug() || chunk.getClass() == ProtoChunk.class) {
			sections = ((ChunkAccess) chunk).getSections();
			bottom = ((ChunkAccess) chunk).getMinSection();
		} else {
			kinds = ANYTHING;
			return;
		}
		if (y < bottom || y >= bottom + sections.length) {
			kinds = NOTHING;
		} else {
			section = sections[y - bottom];
			kinds = Kinds.in(section);
		}
	}
}
