package de.raindancer118.damascium.horizon;

import it.unimi.dsi.fastutil.longs.LongArrayList;

/** Decides which tiles are drawn: fine ones nearby, coarse ones far away, and never two in the same place. See docs/proof/horizon.md, 3. */
final class TileTree {
	enum State {
		/** Can be drawn. */
		READY,
		/** There is nothing to draw, because nobody knows anything about it or because the blocks themselves are there. */
		NOTHING,
		/** Not there yet. */
		MISSING
	}

	interface Tiles {
		State state(long tile);
	}

	private static final double DIAGONAL = Math.sqrt(3);

	private final Tiles tiles;
	/** What to draw. */
	final LongArrayList drawn = new LongArrayList();
	/** What should be there to draw it instead of something coarser or nothing. */
	final LongArrayList wanted = new LongArrayList();
	private double x;
	private double z;
	private double reach;
	private double cell;

	TileTree(Tiles tiles) {
		this.tiles = tiles;
	}

	/**
	 * @param pixels how many of them a block covers at the distance of one block
	 * @param error how many pixels an edge may be off
	 * @return beyond how many blocks cells of one block are fine enough. Twice as far they may have two, and so on
	 */
	static double cellDistance(double pixels, double error) {
		return DIAGONAL * pixels / error;
	}

	/**
	 * Finds what to draw around a place.
	 *
	 * @param reach in blocks
	 * @param cellDistance see {@link #cellDistance}
	 */
	void select(double x, double z, double reach, double cellDistance) {
		this.x = x;
		this.z = z;
		this.reach = reach;
		cell = cellDistance;
		drawn.clear();
		wanted.clear();
		int level = coarsest(reach, cellDistance);
		int size = TileKey.blocks(level);
		for (int tileZ = (int) Math.floor((z - reach) / size); tileZ <= Math.floor((z + reach) / size); tileZ++) {
			for (int tileX = (int) Math.floor((x - reach) / size); tileX <= Math.floor((x + reach) / size); tileX++) {
				visit(TileKey.of(level, tileX, tileZ));
			}
		}
	}

	/** @return the coarsest level that is good enough anywhere in reach */
	static int coarsest(double reach, double cellDistance) {
		int level = 0;
		while (level < TileKey.HIGHEST_LEVEL && cellDistance * (2 << level) <= reach) {
			level++;
		}
		return level;
	}

	/** @return whether nothing is missing there any more */
	private boolean visit(long tile) {
		double distance = TileKey.distance(tile, x, z);
		if (distance > reach) {
			return true;
		}
		var state = tiles.state(tile);
		if (state == State.NOTHING) {
			return true;
		}
		int level = TileKey.level(tile);
		if (level > 0 && distance < cell * (1 << level)) {
			int before = drawn.size();
			if (visitFiner(tile)) {
				return true;
			}
			if (state == State.READY) {
				drawn.size(before);
				drawn.add(tile);
				return true;
			}
			return false;
		}
		if (state == State.READY) {
			drawn.add(tile);
			return true;
		}
		wanted.add(tile);
		// Whoever came from there still has the finer ones
		return level > 0 && replace(tile);
	}

	private boolean visitFiner(long tile) {
		boolean isComplete = true;
		for (int i = 0; i < 4; i++) {
			isComplete &= visit(TileKey.child(tile, i));
		}
		return isComplete;
	}

	/** Draws the four finer ones, if they are all there. */
	private boolean replace(long tile) {
		int before = drawn.size();
		for (int i = 0; i < 4; i++) {
			long finer = TileKey.child(tile, i);
			var state = tiles.state(finer);
			if (state == State.MISSING) {
				drawn.size(before);
				return false;
			}
			if (state == State.READY) {
				drawn.add(finer);
			}
		}
		return true;
	}
}
