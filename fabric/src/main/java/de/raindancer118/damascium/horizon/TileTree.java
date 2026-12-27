package de.raindancer118.damascium.horizon;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;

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

		/**
		 * Whether no face of this one, which is ready, goes from one of its {@link Parts} into the next. Asked about those that stand in.
		 */
		boolean isInParts(long tile);
	}

	private static final double DIAGONAL = Math.sqrt(3);
	/** A tile that is so many levels coarser stands in for 16 others, for each of them until it is there. */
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
	/** Which {@link Parts} of a stand-in are left to finer tiles. */
	private final Long2IntOpenHashMap finer = new Long2IntOpenHashMap();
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
		finer.clear();
		isCovered = true;
		int level = root(reach, cellDistance);
		int size = TileKey.blocks(level);
		for (int tileZ = (int) Math.floor((z - reach) / size); tileZ <= Math.floor((z + reach) / size); tileZ++) {
			for (int tileX = (int) Math.floor((x - reach) / size); tileX <= Math.floor((x + reach) / size); tileX++) {
				isCovered &= visit(TileKey.of(level, tileX, tileZ)) == Parts.ALL;
			}
		}
	}

	/** @return whether something is drawn wherever there is anything, however coarse it is */
	boolean isCovered() {
		return isCovered;
	}

	/** @return the {@link Parts} of a tile in {@link #drawn} that others are drawn in */
	int finer(long tile) {
		// Asked for every tile in every picture, and most of the time nothing stands in
		return finer.isEmpty() ? 0 : finer.get(tile);
	}

	/** @return whether this tile is too coarse for where it is, and even one of the next finer level would be */
	boolean onlyStandsIn(long tile) {
		return onlyStandsIn(TileKey.level(tile), TileKey.distance(tile, x, z));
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

	/** @return the {@link Parts} of it where nothing is missing any more */
	private int visit(long tile) {
		double distance = TileKey.distance(tile, x, z);
		if (distance > reach) {
			return Parts.ALL;
		}
		if (onlyStandsIn(TileKey.level(tile), distance)) {
			return visitStandIn(tile);
		}
		var state = tiles.state(tile);
		if (state == State.NOTHING) {
			empty.add(tile);
		}
		if (state == State.NOTHING || state == State.HIDDEN) {
			return Parts.ALL;
		}
		int level = TileKey.level(tile);
		if (level > 0 && distance < cell * (1 << level)) {
			int before = drawn.size();
			int covered = visitFiner(tile);
			if (covered != Parts.ALL && state == State.READY) {
				drawn.size(before);
				drawn.add(tile);
				return Parts.ALL;
			}
			return covered;
		}
		if (state == State.READY) {
			drawn.add(tile);
			return Parts.ALL;
		}
		wanted.add(tile);
		// Whoever came from there still has the finer ones
		return level > 0 && replace(tile) || state == State.SHOWN ? Parts.ALL : 0;
	}

	/** @return whether even the next finer level is too coarse at this distance */
	private boolean onlyStandsIn(int level, double distance) {
		return level >= COARSER && distance < cell * (1 << level - 1);
	}

	/** Nobody asks for its state as long as it is not needed, so after a while it is forgotten. */
	private int visitStandIn(long tile) {
		int before = drawn.size();
		int others = standIns.size();
		int covered = visitFiner(tile);
		if (covered == Parts.ALL) {
			return Parts.ALL;
		}
		var state = tiles.state(tile);
		if (state == State.READY) {
			int left = tiles.isInParts(tile) ? covered : 0;
			leaveOnly(left, tile, before);
			drawn.add(tile);
			finer.put(tile, left);
			standIns.size(others);
			return Parts.ALL;
		}
		if (state == State.MISSING && isFinestStandIn(tile)) {
			standIns.add(tile);
		}
		return covered;
	}

	/** Of what is drawn since then, keeps only what lies in these parts of a tile. */
	private void leaveOnly(int parts, long tile, int since) {
		int kept = since;
		for (int i = since; i < drawn.size(); i++) {
			long other = drawn.getLong(i);
			if ((parts >> Parts.of(tile, other) & 1) != 0) {
				drawn.set(kept++, other);
			}
		}
		drawn.size(kept);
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

	private int visitFiner(long tile) {
		int covered = 0;
		for (int i = 0; i < 4; i++) {
			covered |= Parts.ofParent(i, visit(TileKey.child(tile, i)));
		}
		return covered;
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
