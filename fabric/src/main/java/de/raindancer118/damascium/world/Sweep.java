package de.raindancer118.damascium.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Cursor3D;
import net.minecraft.util.BitStorage;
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
	/** So many sections are around a small box that lies in a corner. Boxes with more of them look when they get there. */
	private static final int FEW = 8;

	/**
	 * What lies in one of the sections.
	 *
	 * @param section null if there is none, or if only Minecraft knows what is there
	 */
	private record Part(BlockGetter chunk, LevelChunkSection section, BitStorage blocks, int[] each, int kinds) {
		private static final Part EMPTY = new Part(null, null, null, null, NOTHING);
	}

	private final CollisionGetter blocks;
	private final Cursor3D cursor;
	private final AABB box;
	/** The first section. */
	private final int fromX;
	private final int fromY;
	private final int fromZ;
	private final int partsY;
	private final int partsZ;
	private final Part[] parts;
	/** The kinds of all parts together. */
	private final int all;
	/** Next place to look at, counted from the corner of the cursor. */
	private int x;
	private int y;
	private int z;
	/** Where the cursor stands. */
	private Part part;
	private boolean atCube;

	public Sweep(CollisionGetter blocks, Cursor3D cursor, AABB box) {
		this.blocks = blocks;
		this.cursor = cursor;
		this.box = box;
		fromX = cursor.originX >> 4;
		fromY = cursor.originY >> 4;
		fromZ = cursor.originZ >> 4;
		int partsX = (cursor.originX + cursor.width - 1 >> 4) - fromX + 1;
		partsY = (cursor.originY + cursor.height - 1 >> 4) - fromY + 1;
		partsZ = (cursor.originZ + cursor.depth - 1 >> 4) - fromZ + 1;
		parts = new Part[partsX * partsY * partsZ];
		all = parts.length > FEW ? ANYTHING : findAll(partsX);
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
				int inside = needed(edges, y == 0) & all, ends = needed(edges + 1, false) & all;
				if ((inside | ends) == 0) {
					continue;
				}
				while (x < width) {
					boolean end = x == 0 || x == width - 1;
					int needed = end ? ends : inside;
					if (needed == 0) {
						x = end ? x + 1 : width - 1;
						continue;
					}
					int blockX = cursor.originX + x;
					var part = part(blockX >> 4, blockY >> 4, blockZ >> 4);
					if ((part.kinds & needed) == 0) {
						// The rest of the row up to its last block is alike
						x += end ? 1 : Math.min(16 - (blockX & 15), width - 1 - x);
					} else if (mayCollide(part, needed, blockX, blockY, blockZ)) {
						this.part = part;
						cursor.x = x;
						cursor.y = y;
						cursor.z = z;
						this.x = x + 1;
						this.y = y;
						this.z = z;
						return true;
					} else {
						x++;
					}
				}
			}
		}
		this.z = depth;
		return false;
	}

	/** Outside the box itself only blocks count that are larger than one block. */
	private static int needed(int edges, boolean bottom) {
		return switch (edges) {
			case 0 -> Kinds.HARD;
			case 1 -> bottom ? Kinds.LARGE | Kinds.TALL : Kinds.LARGE;
			case 2 -> Kinds.PISTON;
			default -> NOTHING;
		};
	}

	private boolean mayCollide(Part part, int needed, int x, int y, int z) {
		atCube = false;
		if (part.section == null) {
			return true;
		}
		int block = part.blocks.get((y & 15) << 8 | (z & 15) << 4 | x & 15);
		int kinds = block < part.each.length ? part.each[block] : Kinds.of(part.section.getBlockState(x & 15, y & 15, z & 15));
		atCube = (kinds & Kinds.CUBE) != 0;
		return (kinds & needed) != 0 && (!atCube || box.intersects(x, y, z, x + 1.0, y + 1.0, z + 1.0));
	}

	/** @return true if the cursor stands at a full block that touches the box */
	boolean isAtCube() {
		return atCube;
	}

	/** @param pos where the cursor stands */
	BlockState state(BlockPos pos) {
		return part.section == null ? part.chunk.getBlockState(pos) : part.section.getBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
	}

	private Part part(int x, int y, int z) {
		int place = ((x - fromX) * partsZ + z - fromZ) * partsY + y - fromY;
		var part = parts[place];
		return part != null ? part : (parts[place] = find(blocks.getChunkForCollisions(x, z), y));
	}

	private int findAll(int partsX) {
		int all = NOTHING;
		for (int x = 0, place = 0; x < partsX; x++) {
			for (int z = 0; z < partsZ; z++) {
				var chunk = blocks.getChunkForCollisions(fromX + x, fromZ + z);
				for (int y = 0; y < partsY; y++) {
					all |= (parts[place++] = find(chunk, fromY + y)).kinds;
				}
			}
		}
		return all;
	}

	private static Part find(BlockGetter chunk, int y) {
		if (chunk == null) {
			return Part.EMPTY;
		}
		if ((chunk.getClass() != LevelChunk.class || ((LevelChunk) chunk).getLevel().isDebug()) && chunk.getClass() != ProtoChunk.class) {
			return new Part(chunk, null, null, null, ANYTHING);
		}
		var known = (ChunkAccess) chunk;
		int place = y - known.getMinSection();
		if (place < 0 || place >= known.getSectionsCount()) {
			return Part.EMPTY;
		}
		var section = known.getSection(place);
		var data = section.getStates().data;
		var seen = Kinds.look(section, data.palette());
		return new Part(chunk, section, data.storage(), seen.each(), seen.kinds());
	}
}
