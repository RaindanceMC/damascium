package de.raindancer118.damascium.engine;

import java.util.Arrays;

/**
 * Takes the quads of blocks and liquids and stores them packed, sorted by layer and side. The highest byte of a corner's colour says how
 * bright it is, as Minecraft never needs the transparency there.
 */
class MeshSink {
	private static final int[] NOTHING = {};

	private final QuadStore store = new QuadStore();
	/** Whether the block at hand is full and nothing can be seen through it. */
	private boolean isClosed;
	/** See {@link Mesh#leaks}. */
	private int leaks;
	/** See BlockMark, for whatever comes next. */
	private int mark;
	/** The quad at hand, if it does not come from a model. */
	final int[] quad = new int[Quads.INTS];
	/** Quads of a liquid, see {@link #record}. Null if nobody wants to know. */
	private int[] recorded;

	/** @param marked whether somebody wants to know what each quad belongs to */
	void start(boolean marked) {
		store.start(marked);
	}

	/** What comes next belongs to this block. */
	void mark(int mark) {
		this.mark = mark;
	}

	/** @param isClosed whether what comes next is a full block that nothing can be seen through */
	void closed(boolean isClosed) {
		this.isClosed = isClosed;
	}

	/** A full block has a hole. */
	void leak() {
		leaks = (1 << Quads.SIDES) - 1;
	}

	/** Hands the collected quads over and starts from scratch. */
	void finish(Mesh mesh, float cameraX, float cameraY, float cameraZ) {
		mesh.leaks = leaks;
		leaks = 0;
		store.pack(mesh, cameraX, cameraY, cameraZ);
	}

	/** @return the colour the other way round, with room for the brightness */
	static int stored(int color) {
		return color >> 16 & 0xFF | color & 0xFF00 | (color & 0xFF) << 16;
	}

	/**
	 * Adds a quad of a model somewhere between the blocks.
	 *
	 * @param colors and light one value per corner, see {@link QuadShading}
	 */
	void quad(PackedQuad baked, int layer, float x, float y, float z, int[] colors, int[] light) {
		for (int i = 0; i < 4; i++) {
			var position = baked.quad.position(i);
			int corner = i * Quads.CORNER_INTS;
			quad[corner] = Quads.position(x + position.x()) | Quads.position(y + position.y()) << 16;
			quad[corner + 1] = Quads.position(z + position.z()) | packedLight(light[i]);
			quad[corner + 2] = colors[i];
			quad[corner + 3] = baked.corners[corner + 3];
		}
		store(layer, baked);
	}

	/** The same for a block without offset, which only has to be moved. */
	void quad(PackedQuad baked, int layer, int x, int y, int z, int[] colors, int[] light) {
		int group = group(layer, baked.side);
		noteLeak(group, baked);
		int move = x << 5 | y << 15 | z << 25;
		int at = store.add(group, baked.low + move, baked.high + move, mark);
		if (at < 0) {
			return;
		}
		int[] to = store.quads(group);
		int[] from = baked.corners;
		int moveXY = moveXY(x, y);
		int moveZ = moveZ(z);
		for (int i = 0; i < 4; i++) {
			int corner = i * Quads.CORNER_INTS;
			to[at + corner] = from[corner] + moveXY;
			to[at + corner + 1] = from[corner + 1] + moveZ | packedLight(light[i]);
			to[at + corner + 2] = colors[i];
			to[at + corner + 3] = from[corner + 3];
		}
		store.added(group);
	}

	/** Stores what is in {@link #quad}. */
	void liquid(int layer) {
		if (recorded != null) {
			int length = recorded.length;
			recorded = Arrays.copyOf(recorded, length + Quads.INTS);
			System.arraycopy(quad, 0, recorded, length, Quads.INTS);
		}
		store(layer, null);
	}

	/** From now on keeps the quads of liquids. */
	void record(boolean on) {
		recorded = on ? NOTHING : null;
	}

	/** @return the quads since {@link #record}, moved from this block to the first one */
	int[] recorded(int x, int y, int z) {
		int[] quads = recorded;
		recorded = null;
		int moveXY = moveXY(x, y);
		int moveZ = moveZ(z);
		for (int corner = 0; corner < quads.length; corner += Quads.CORNER_INTS) {
			quads[corner] -= moveXY;
			quads[corner + 1] -= moveZ;
		}
		return quads;
	}

	/** Adds what was recorded in another place. */
	void copies(int layer, int[] quads, int x, int y, int z) {
		int moveXY = moveXY(x, y);
		int moveZ = moveZ(z);
		for (int from = 0; from < quads.length; from += Quads.INTS) {
			for (int corner = 0; corner < Quads.INTS; corner += Quads.CORNER_INTS) {
				quad[corner] = quads[from + corner] + moveXY;
				quad[corner + 1] = quads[from + corner + 1] + moveZ;
				quad[corner + 2] = quads[from + corner + 2];
				quad[corner + 3] = quads[from + corner + 3];
			}
			store(layer, null);
		}
	}

	/** @param baked where the quad at hand comes from, null if nobody knows */
	private void store(int layer, PackedQuad baked) {
		int group = group(layer, layer < Layer.OPAQUE ? Quads.side(quad, 0) : 0);
		noteLeak(group, baked);
		int at = store.add(group, Quads.low(quad, 0), Quads.high(quad, 0), mark);
		if (at >= 0) {
			System.arraycopy(quad, 0, store.quads(group), at, Quads.INTS);
			store.added(group);
		}
	}

	private void noteLeak(int group, PackedQuad baked) {
		if (group < Quads.SIDES && !(isClosed && baked != null && baked.whole)) {
			leaks |= 1 << group;
		}
	}

	private static int group(int layer, int side) {
		return layer < Layer.OPAQUE ? layer * Quads.SIDES + side : Mesh.TRANSLUCENT + layer - Layer.OPAQUE;
	}

	/** So many whole blocks in the units of {@link Quads#position}, where the first two coordinates share a number. */
	private static int moveXY(int x, int y) {
		return x << 11 | y << 27;
	}

	private static int moveZ(int z) {
		return z << 11;
	}

	/**
	 * @param light packed like Minecraft does it.
	 * @return the upper half of a corner's second number
	 */
	private static int packedLight(int light) {
		return (light & 0xFF) << 16 | (light >> 16 & 0xFF) << 24;
	}
}
