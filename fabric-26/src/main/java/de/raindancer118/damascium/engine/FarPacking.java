package de.raindancer118.damascium.engine;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.ToIntFunction;
import org.lwjgl.system.MemoryUtil;

/** What {@link FarQuads} makes of a mesh, in the two buffers that shaders read here, and what has to be known to leave out a part of it. */
final class FarPacking {
	/** With {@link FarQuads#WHOLE}, for what only comes from Distant Horizons. */
	static final int SIDES = 7;
	/** Four of the five numbers of an entry, and the last one. */
	static final int PLACE_BYTES = 16;
	static final int LOOK_BYTES = 4;

	/** One for each thread that has packed something at the same time as others. They take about a megabyte. */
	private static final Queue<FarQuads> PACKERS = new ConcurrentLinkedQueue<>();

	final ByteBuffer places;
	final ByteBuffer looks;
	/** How many entries there are. */
	final int count;
	private final int[] begins = new int[SIDES];
	private final int[] ends = new int[SIDES];
	private final int[] low = new int[3];
	private final int[] high = new int[3];
	/** See {@link FarSight#runs}. */
	private final int[] runs;

	/** Whoever makes one has to {@link #free} it. */
	FarPacking(FarFaces faces) {
		this(quads -> quads.pack(faces));
	}

	/**
	 * Faces of Distant Horizons.
	 * @param corners four of them for each
	 */
	FarPacking(ByteBuffer corners, int count) {
		this(quads -> quads.pack(corners, count));
	}

	private FarPacking(ToIntFunction<FarQuads> pack) {
		var known = PACKERS.poll();
		var quads = known == null ? new FarQuads() : known;
		count = pack.applyAsInt(quads);
		places = MemoryUtil.memAlloc(count * PLACE_BYTES);
		looks = MemoryUtil.memAlloc(count * LOOK_BYTES);
		var entries = quads.entries();
		for (int i = 0; i < count; i++) {
			int at = i * FarQuads.BYTES;
			places.putLong(i * PLACE_BYTES, entries.getLong(at)).putLong(i * PLACE_BYTES + 8, entries.getLong(at + 8));
			looks.putInt(i * LOOK_BYTES, entries.getInt(at + PLACE_BYTES));
		}
		findSides(quads.blocks());
		runs = FarSight.runs(quads.blocks());
		PACKERS.add(quads);
	}

	private void findSides(ByteBuffer blocks) {
		Arrays.fill(low, Integer.MAX_VALUE);
		for (int block = 0; block < count / Quads.BLOCK; block++) {
			int at = block * FarQuads.BLOCK_BYTES;
			int sides = blocks.getInt(at + 12) >>> 24;
			if (sides == 0) {
				continue;
			}
			for (int side = 0; side < SIDES; side++) {
				if ((sides >> side & 1) != 0) {
					begins[side] = ends[side] == 0 ? block : begins[side];
					ends[side] = block + 1;
				}
			}
			for (int axis = 0; axis < 3; axis++) {
				low[axis] = Math.min(low[axis], blocks.getShort(at + 2 * axis) & 0xFFFF);
				high[axis] = Math.max(high[axis], blocks.getShort(at + 6 + 2 * axis) & 0xFFFF);
			}
		}
	}

	void free() {
		MemoryUtil.memFree(places);
		MemoryUtil.memFree(looks);
	}

	void describe(FarTerrain.Mesh mesh) {
		System.arraycopy(begins, 0, mesh.begins, 0, SIDES);
		System.arraycopy(ends, 0, mesh.ends, 0, SIDES);
		System.arraycopy(low, 0, mesh.low, 0, 3);
		System.arraycopy(high, 0, mesh.high, 0, 3);
		mesh.runs = runs;
	}
}
