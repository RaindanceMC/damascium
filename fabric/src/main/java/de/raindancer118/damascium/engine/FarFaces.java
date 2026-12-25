package de.raindancer118.damascium.engine;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Collects rectangles for {@link FarTerrain#pack}, in the form that Distant Horizons sends them, and with textures. */
public final class FarFaces {
	public static final int DOWN = 0;
	public static final int UP = 1;
	public static final int NORTH = 2;
	public static final int SOUTH = 3;
	public static final int WEST = 4;
	public static final int EAST = 5;

	private static final int CORNER_BYTES = FarQuads.QUAD_BYTES / 4;
	private static final int AT_FIRST = 1024;

	private ByteBuffer data = direct(AT_FIRST * FarQuads.QUAD_BYTES);
	private int count;

	private static ByteBuffer direct(int bytes) {
		return ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder());
	}

	/**
	 * Adds a face whose lowest corner is at x, y and z.
	 *
	 * @param along its size along x, or along z if it looks west or east
	 * @param across its size along y, or along z if it looks down or up
	 * @param light as in the shaders of Minecraft, blocks in the lower four bits and the sky in the others
	 * @param material one of the numbers that packs know from Distant Horizons
	 * @param color red in the lowest byte
	 * @param texture its number in {@link FarTextures}, or 0 for none
	 * @param edges what stands around it, one bit each. See farDarkness in edges.glsl
	 */
	public void add(int side, int x, int y, int z, int along, int across, int light, int material, int color, int texture, int edges) {
		int at = count * FarQuads.QUAD_BYTES;
		if (at == data.capacity()) {
			data = direct(2 * at).put(data.clear()).clear();
		}
		count++;
		int ends = FarQuads.CORNERS[side];
		for (int i = 0; i < 4; i++, at += CORNER_BYTES, ends >>>= 8) {
			int first = (ends & 1) * along;
			int second = (ends >> 1 & 1) * across;
			boolean isLevel = side <= UP;
			boolean isAcrossX = side <= SOUTH;
			data.putShort(at, (short) (isAcrossX ? x + first : x));
			data.putShort(at + 2, (short) (isLevel ? y : y + second));
			data.putShort(at + 4, (short) (isLevel ? z + second : isAcrossX ? z : z + first));
			// Distant Horizons has it the other way round
			data.put(at + 6, (byte) (light << 4 | light >> 4 & 0xF));
			data.put(at + 7, (byte) (ends >> 2 & 0x3F));
			data.putInt(at + 8, color);
			data.put(at + 12, (byte) material);
			data.put(at + 13, (byte) side);
			data.putShort(at + 14, (short) ((ends & 3) == 3 ? edges : texture));
		}
	}

	public int count() {
		return count;
	}

	/** @return all faces so far. Only good until the next one is added */
	public ByteBuffer data() {
		return data.slice(0, count * FarQuads.QUAD_BYTES).order(ByteOrder.nativeOrder());
	}

	public void clear() {
		count = 0;
	}
}
