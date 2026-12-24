package de.raindancer118.damascium.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Cursor3D;
import net.minecraft.util.BitStorage;
import net.minecraft.world.level.BlockCollisions;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;

/**
 * Moves the cursor of {@link BlockCollisions} over the blocks around a box in Minecraft's order, but only stops where a collision is
 * possible. {@link BlockKinds} rules out most blocks by their bits and whole sections by the union of these. Theorem 3 of
 * docs/proof/world.md. Taking a whole section at a time is an idea of Lithium (LGPL-3.0, CaffeineMC).
 */
public final class CollisionSweep {
	private static final int NO_KINDS = 0;
	private static final int ALL_KINDS = -1;
	/**
	 * A small box in the corner of a section touches this many. If there are at most that many, all of them are loaded at the beginning,
	 * and
	 * often no block has to be visited. Around larger boxes each section is loaded when the cursor gets there.
	 */
	private static final int MAX_EAGER_SECTIONS = 8;

	/**
	 * What the sweep needs of a section, read once.
	 *
	 * @param section null if there is none, or if only the chunk knows its blocks
	 * @param kinds everything that may be in there, see {@link BlockKinds}
	 */
	private record SectionView(BlockGetter chunk, LevelChunkSection section, BitStorage blocks, int[] kindsByIndex, int kinds) {
		private static final SectionView EMPTY = new SectionView(null, null, null, null, NO_KINDS);
	}

	private final CollisionGetter blocks;
	private final Cursor3D cursor;
	private final AABB box;
	/** Coordinates of the first section. */
	private final int fromX;
	private final int fromY;
	private final int fromZ;
	/** How many sections there are in these directions. */
	private final int sizeY;
	private final int sizeZ;
	/** By x, then z, then y. Null for those that are not loaded yet. */
	private final SectionView[] views;
	/** The kinds of all sections together. */
	private final int allKinds;
	/** The next place to visit, relative to the corner of the cursor. */
	private int x;
	private int y;
	private int z;
	/** The section in which the cursor stands. */
	private SectionView view;
	private boolean isAtFullCube;

	public CollisionSweep(CollisionGetter blocks, Cursor3D cursor, AABB box) {
		this.blocks = blocks;
		this.cursor = cursor;
		this.box = box;
		fromX = cursor.originX >> 4;
		fromY = cursor.originY >> 4;
		fromZ = cursor.originZ >> 4;
		int sizeX = (cursor.originX + cursor.width - 1 >> 4) - fromX + 1;
		sizeY = (cursor.originY + cursor.height - 1 >> 4) - fromY + 1;
		sizeZ = (cursor.originZ + cursor.depth - 1 >> 4) - fromZ + 1;
		views = new SectionView[sizeX * sizeY * sizeZ];
		allKinds = views.length > MAX_EAGER_SECTIONS ? ALL_KINDS : loadAll(sizeX);
	}

	/** @return true if the cursor stands at a block that may collide, false at the end */
	public boolean advance() {
		var cursor = this.cursor;
		int width = cursor.width, height = cursor.height, depth = cursor.depth;
		int x = this.x, y = this.y, z = this.z;
		for (; z < depth; z++, y = 0) {
			int blockZ = cursor.originZ + z;
			for (; y < height; y++, x = 0) {
				int blockY = cursor.originY + y;
				int outsideAxes = (y == 0 || y == height - 1 ? 1 : 0) + (z == 0 || z == depth - 1 ? 1 : 0);
				int inRow = relevantKinds(outsideAxes, y == 0) & allKinds;
				int atRowEnds = relevantKinds(outsideAxes + 1, false) & allKinds;
				if ((inRow | atRowEnds) == 0) {
					continue;
				}
				while (x < width) {
					boolean isRowEnd = x == 0 || x == width - 1;
					int relevant = isRowEnd ? atRowEnds : inRow;
					if (relevant == 0) {
						x = isRowEnd ? x + 1 : width - 1;
						continue;
					}
					int blockX = cursor.originX + x;
					var view = viewAt(blockX >> 4, blockY >> 4, blockZ >> 4);
					if ((view.kinds & relevant) == 0) {
						// Nothing in this section matters, so continue in the next one or at the end of the row
						x += isRowEnd ? 1 : Math.min(16 - (blockX & 15), width - 1 - x);
					} else if (mayCollide(view, relevant, blockX, blockY, blockZ)) {
						this.view = view;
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

	/**
	 * The cursor also visits one layer of blocks around the box, and there only blocks count that are larger than one block.
	 *
	 * @param outsideAxes on how many axes the place lies in that layer
	 * @param isBottom whether it lies below the box
	 */
	private static int relevantKinds(int outsideAxes, boolean isBottom) {
		return switch (outsideAxes) {
			case 0 -> BlockKinds.COLLIDES;
			case 1 -> isBottom ? BlockKinds.LARGE | BlockKinds.TALL : BlockKinds.LARGE;
			case 2 -> BlockKinds.MOVING_PISTON;
			default -> NO_KINDS;
		};
	}

	private boolean mayCollide(SectionView view, int relevant, int x, int y, int z) {
		isAtFullCube = false;
		if (view.section == null) {
			return true;
		}
		int index = view.blocks.get((y & 15) << 8 | (z & 15) << 4 | x & 15);
		int kinds = index < view.kindsByIndex.length ? view.kindsByIndex[index]
				: BlockKinds.of(view.section.getBlockState(x & 15, y & 15, z & 15));
		isAtFullCube = (kinds & BlockKinds.FULL_CUBE) != 0;
		return (kinds & relevant) != 0 && (!isAtFullCube || box.intersects(x, y, z, x + 1.0, y + 1.0, z + 1.0));
	}

	/** @return true if the cursor stands at a full cube that touches the box */
	boolean isAtFullCube() {
		return isAtFullCube;
	}

	/** @param pos where the cursor stands */
	BlockState stateAt(BlockPos pos) {
		return view.section == null ? view.chunk.getBlockState(pos)
				: view.section.getBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
	}

	private SectionView viewAt(int x, int y, int z) {
		int index = ((x - fromX) * sizeZ + z - fromZ) * sizeY + y - fromY;
		var view = views[index];
		if (view == null) {
			view = load(blocks.getChunkForCollisions(x, z), y);
			views[index] = view;
		}
		return view;
	}

	private int loadAll(int sizeX) {
		int union = NO_KINDS;
		int index = 0;
		for (int x = 0; x < sizeX; x++) {
			for (int z = 0; z < sizeZ; z++) {
				var chunk = blocks.getChunkForCollisions(fromX + x, fromZ + z);
				for (int y = 0; y < sizeY; y++) {
					var view = load(chunk, fromY + y);
					views[index++] = view;
					union |= view.kinds;
				}
			}
		}
		return union;
	}

	private static SectionView load(BlockGetter chunk, int sectionY) {
		if (chunk == null) {
			return SectionView.EMPTY;
		}
		if (!VersionedQuestions.knowsSections(chunk)) {
			return new SectionView(chunk, null, null, null, ALL_KINDS);
		}
		var known = (ChunkAccess) chunk;
		int index = known.getSectionIndexFromSectionY(sectionY);
		if (index < 0 || index >= known.getSectionsCount()) {
			return SectionView.EMPTY;
		}
		var section = known.getSection(index);
		var data = section.getStates().data;
		var kinds = BlockKinds.ofPalette(section, data.palette());
		return new SectionView(chunk, section, data.storage(), kinds.byIndex(), kinds.union());
	}
}
