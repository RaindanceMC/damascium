package de.raindancer118.damascium.horizon;

import java.util.BitSet;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.util.Mth;

/**
 * The ring around the player in which every pixel decides for itself between terrain nearby and far terrain, so that no line shows where
 * one ends. That needs far terrain wherever there are chunks in it. See docs/proof/horizon.md, 6.
 */
final class SharedRing {
	private static final int CHUNK = SectionPos.SECTION_SIZE;
	/** How wide it is, in blocks: a part of the render distance within these bounds. */
	private static final double PART = 1 / 8.0;
	private static final double LEAST_WIDTH = 6;
	private static final double MOST_WIDTH = 32;
	/** So many blocks further than the render distance is the farthest corner of any chunk that is drawn. */
	static final int BEYOND = 3 * CHUNK;
	/** Cells along each axis of a tile that say by themselves whether they are known. */
	static final int CELLS = 4;
	private static final double SECONDS_TO_COME = 1;
	private static final double SECONDS_TO_GO = 0.25;

	private int centerX;
	private int centerZ;
	private int chunks;
	/** Chunks along each axis of the square that the next two are for. */
	private int side;
	private BitSet all = new BitSet();
	/** Those that nobody has told about yet. */
	private BitSet missing = new BitSet();
	/** From 0 to 1. */
	private double shown;

	private static double width(int blocks) {
		return Mth.clamp(blocks * PART, LEAST_WIDTH, MOST_WIDTH);
	}

	/**
	 * @return how far away from the player the last pixels end that show terrain nearby. No chunk that is not drawn is nearer than that
	 */
	static double lastEnd(int blocks) {
		return blocks - width(blocks) / 2;
	}

	static double firstEnd(int blocks) {
		return lastEnd(blocks) - width(blocks);
	}

	/** @return in how many chunks around the player far terrain is not needed */
	static int nearOnly(int chunks) {
		return Math.min(chunks / 2, chunks - 2);
	}

	/** Begins with the question whether far terrain is wherever there are chunks in the ring. */
	void ask(int centerX, int centerZ, int chunks) {
		this.centerX = centerX;
		this.centerZ = centerZ;
		if (this.chunks != chunks) {
			this.chunks = chunks;
			side = 2 * chunks + 3;
			all = chunksOf(chunks, side);
		}
		missing = (BitSet) all.clone();
	}

	/** Those that are drawn and may reach into the ring, wherever in the chunk in the middle the player stands. */
	private static BitSet chunksOf(int chunks, int side) {
		var all = new BitSet(side * side);
		double begin = firstEnd(chunks * CHUNK) / CHUNK;
		for (int i = 0; i < side * side; i++) {
			int awayX = i % side - side / 2;
			int awayZ = i / side - side / 2;
			all.set(i, Math.hypot(Math.abs(awayX) + 1, Math.abs(awayZ) + 1) > begin
					&& ChunkTrackingView.isInViewDistance(0, 0, chunks, awayX, awayZ));
		}
		return all;
	}

	/** @param known one bit for each of the cells of a tile that is drawn, x first */
	void tell(long tile, int known) {
		int size = 1 << TileKey.level(tile);
		int firstX = TileKey.x(tile) * CELLS * size - centerX + side / 2;
		int firstZ = TileKey.z(tile) * CELLS * size - centerZ + side / 2;
		if (firstX >= side || firstZ >= side || firstX + CELLS * size <= 0 || firstZ + CELLS * size <= 0) {
			return;
		}
		for (int cell = 0; cell < CELLS * CELLS; cell++) {
			int fromX = Math.max(0, firstX + cell % CELLS * size);
			int toX = Math.min(side, firstX + (cell % CELLS + 1) * size);
			int toZ = Math.min(side, firstZ + (cell / CELLS + 1) * size);
			for (int z = Math.max(0, firstZ + cell / CELLS * size); (known >> cell & 1) != 0 && fromX < toX && z < toZ; z++) {
				missing.clear(z * side + fromX, z * side + toX);
			}
		}
	}

	boolean isCovered() {
		return missing.isEmpty();
	}

	/** Lets it come from outside or go back there, once per picture. */
	void move(boolean isWanted, long nanos) {
		double seconds = nanos / 1e9;
		shown = Mth.clamp(shown + (isWanted ? seconds / SECONDS_TO_COME : -seconds / SECONDS_TO_GO), 0, 1);
	}

	boolean isShown() {
		return shown > 0;
	}

	/** @return where it is right now, on its way to {@link #firstEnd} */
	double begin() {
		return firstEnd(chunks * CHUNK) + away();
	}

	double end() {
		return lastEnd(chunks * CHUNK) + away();
	}

	private double away() {
		double left = 1 - shown;
		return left * left * (chunks * CHUNK + BEYOND - firstEnd(chunks * CHUNK));
	}
}
