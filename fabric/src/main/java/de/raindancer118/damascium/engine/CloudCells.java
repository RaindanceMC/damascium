package de.raindancer118.damascium.engine;

import java.util.Arrays;

/** Finds the faces of the clouds that can be seen. Every pixel of the texture is a cloud of 12x4x12 blocks. */
final class CloudCells {
	static final int SIZE = 256;
	static final int BOTTOM = 0;
	static final int TOP = 1;
	static final int WEST = 2;
	static final int EAST = 3;
	static final int NORTH = 4;
	static final int SOUTH = 5;

	/** Minecraft shows this many clouds around the camera, more to the south and east than to the other sides. */
	private static final int FROM = -24;
	private static final int TO = 40;
	private static final int FLAT = 32;
	/** Minecraft drops pixels with an alpha below 0.1, after multiplying by 0.8. */
	private static final int LEAST_ALPHA = 32;

	private final int[] pixels;

	/** @param pixels ABGR */
	CloudCells(int[] pixels) {
		this.pixels = pixels;
	}

	static int wrap(int pixel) {
		return pixel & SIZE - 1;
	}

	private int pixel(int x, int z) {
		return pixels[wrap(x) + wrap(z) * SIZE];
	}

	private boolean isCloud(int x, int z) {
		return pixel(x, z) >>> 24 >= LEAST_ALPHA;
	}

	/**
	 * @param cameraX and cameraZ the cloud above or below the camera, which must not be inside the layer itself
	 * @return two numbers per face: 8 bits x, 8 bits z, both plus 64, and the side. Then the color. No face is covered by a later one.
	 */
	int[] build(int cameraX, int cameraZ, boolean fromBelow, boolean thick) {
		int from = thick ? FROM : -FLAT;
		int to = thick ? TO : FLAT;
		var faces = new Faces();
		// Whoever looks from below sees the bottom of a cloud before anything behind it
		for (int z = from; z < to; z++) {
			for (int x = from; x < to; x++) {
				if (isCloud(cameraX + x, cameraZ + z)) {
					faces.add(x, z, fromBelow || !thick ? BOTTOM : TOP, pixel(cameraX + x, cameraZ + z));
				}
			}
		}
		for (int distance = 1; thick && distance < 2 * TO; distance++) {
			for (int x = Math.max(from, -distance); x <= Math.min(to - 1, distance); x++) {
				int z = distance - Math.abs(x);
				sides(faces, cameraX, cameraZ, x, z, from, to);
				if (z != 0) {
					sides(faces, cameraX, cameraZ, x, -z, from, to);
				}
			}
		}
		return faces.finish();
	}

	private void sides(Faces faces, int cameraX, int cameraZ, int x, int z, int from, int to) {
		int atX = cameraX + x;
		int atZ = cameraZ + z;
		if (z < from || z >= to || !isCloud(atX, atZ)) {
			return;
		}
		if (x != 0 && !isCloud(atX - Integer.signum(x), atZ)) {
			faces.add(x, z, x > 0 ? WEST : EAST, pixel(atX, atZ));
		}
		if (z != 0 && !isCloud(atX, atZ - Integer.signum(z))) {
			faces.add(x, z, z > 0 ? NORTH : SOUTH, pixel(atX, atZ));
		}
	}

	private static final class Faces {
		private int[] data = new int[4096];
		private int length;

		void add(int x, int z, int side, int color) {
			if (length == data.length) {
				data = Arrays.copyOf(data, 2 * length);
			}
			data[length++] = x + 64 | z + 64 << 8 | side << 16;
			data[length++] = color;
		}

		int[] finish() {
			return Arrays.copyOf(data, length);
		}
	}
}
