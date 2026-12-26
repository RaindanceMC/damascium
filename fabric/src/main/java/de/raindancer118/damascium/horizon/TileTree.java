package de.raindancer118.damascium.horizon;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

/** Decides which tiles are drawn: fine ones nearby, coarse ones far away, and never two in the same place. See docs/proof/horizon.md, 3. */
final class TileTree {
	enum State {
		/** Can be drawn. */
		READY,
		/** There is nothing to draw, because nobody knows anything about it. */
		NOTHING,
		/** The blocks themselves are there, and nothing else is needed. */
		HIDDEN,
		/** Not there yet, but the blocks themselves are, so nothing coarser has to stand in for it. */
		SHOWN,
		/** Not there yet. */
		MISSING
	}

	interface Tiles {
		State state(long tile);
	}

	private static final double DIAGONAL = Math.sqrt(3);
	/** A tile that is so many levels coarser stands in for 16 others until all of them are there. */
	private static final int COARSER = 2;

	private final Tiles tiles;
	/** What to draw. */
	final LongArrayList drawn = new LongArrayList();
	/** Where there is nothing to draw. */
	final LongArrayList empty = new LongArrayList();
	/** What should be there to draw it instead of something coarser or nothing. */
	final LongArrayList wanted = new LongArrayList();
	/** What would hide most of what is missing for now. */
	final LongArrayList standIns = new LongArrayList();
	/** Stand-ins that nobody needs any more. Where something new comes into reach, the others stay as fine as they are. */
	private LongOpenHashSet replaced = new LongOpenHashSet();
	private LongOpenHashSet replacedBefore = new LongOpenHashSet();
	private boolean isCovered;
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
		empty.clear();
		wanted.clear();
		standIns.clear();
		var free = replacedBefore;
		replacedBefore = replaced;
		replaced = free;
		replaced.clear();
		isCovered = true;
		int level = root(reach, cellDistance);
		int size = TileKey.blocks(level);
		for (int tileZ = (int) Math.floor((z - reach) / size); tileZ <= Math.floor((z + reach) / size); tileZ++) {
			for (int tileX = (int) Math.floor((x - reach) / size); tileX <= Math.floor((x + reach) / size); tileX++) {
				isCovered &= visit(TileKey.of(level, tileX, tileZ));
			}
		}
	}

	/** @return whether something is drawn wherever there is anything, however coarse it is */
	boolean isCovered() {
		return isCovered;
	}

	/** @return the coarsest level that is good enough anywhere in reach */
	static int coarsest(double reach, double cellDistance) {
		int level = 0;
		while (level < TileKey.HIGHEST_LEVEL && cellDistance * (2 << level) <= reach) {
			level++;
		}
		return level;
	}

	/** @return the level of the tiles that all others are in */
	static int root(double reach, double cellDistance) {
		return Math.min(TileKey.HIGHEST_LEVEL, coarsest(reach, cellDistance) + COARSER);
	}

	/** @return whether nothing is missing there any more */
	private boolean visit(long tile) {
		double distance = TileKey.distance(tile, x, z);
		if (distance > reach) {
			return true;
		}
		if (onlyStandsIn(TileKey.level(tile), distance)) {
			return visitStandIn(tile);
		}
		var state = tiles.state(tile);
		if (state == State.NOTHING) {
			empty.add(tile);
		}
		if (state == State.NOTHING || state == State.HIDDEN) {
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
		return level > 0 && replace(tile) || state == State.SHOWN;
	}

	/** @return whether even the next finer level is too coarse at this distance */
	private boolean onlyStandsIn(int level, double distance) {
		return level >= COARSER && distance < cell * (1 << level - 1);
	}

	private boolean visitStandIn(long tile) {
		boolean isReplaced = replacedBefore.contains(tile);
		var state = isReplaced ? State.NOTHING : tiles.state(tile);
		if (state == State.HIDDEN) {
			return true;
		}
		int before = drawn.size();
		int others = standIns.size();
		boolean isComplete = visitFiner(tile);
		if (isComplete || isReplaced) {
			replaced.add(tile);
			return isComplete;
		}
		if (state == State.READY) {
			drawn.size(before);
			drawn.add(tile);
			standIns.size(others);
			return true;
		}
		if (state == State.MISSING && isFinestStandIn(tile)) {
			standIns.add(tile);
		}
		return false;
	}

	private boolean isFinestStandIn(long tile) {
		for (int i = 0; i < 4; i++) {
			long finer = TileKey.child(tile, i);
			double distance = TileKey.distance(finer, x, z);
			if (distance <= reach && !onlyStandsIn(TileKey.level(finer), distance)) {
				return true;
			}
		}
		return false;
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
			if (state == State.MISSING || state == State.SHOWN) {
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
