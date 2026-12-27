package de.raindancer118.damascium.engine;

import java.nio.ByteBuffer;

/** A box of sections, with a bit for each of them that is drawn from its blocks. See farBit in far.glsl. */
public final class NearSections {
	public static final NearSections NONE = new NearSections(0, 0, 0, 0, 0);
	/** Its place and one number that nobody needs. */
	private static final int HEAD_BYTES = 16;

	final int x;
	final int y;
	final int z;
	/** Along x and z. */
	final int side;
	final int height;
	private final long[] bits;
	/** Tells whoever has a copy whether something came since. */
	private int additions;

	/** An empty one that begins at this section. */
	NearSections(int x, int y, int z, int side, int height) {
		this.x = x;
		this.y = y;
		this.z = z;
		this.side = side;
		this.height = height;
		// The shaders read 128 bits at a time
		bits = new long[(side * side * height + 127 >> 7) * 2];
	}

	/**
	 * @return the sections that are built and drawn while the camera is in this column. A square of them is kept, but only a circle drawn
	 */
	static NearSections of(Grid grid, int cameraX, int cameraZ) {
		var near = new NearSections(grid.centerX - grid.width / 2, grid.bottom, grid.centerZ - grid.width / 2, grid.width, grid.height);
		for (int slot = 0; slot < grid.slots(); slot++) {
			near.addIfReady(grid, slot, cameraX, cameraZ);
		}
		return near;
	}

	void addIfReady(Grid grid, int slot, int cameraX, int cameraZ) {
		if (grid.state[slot] == Grid.READY && grid.isInView(cameraX, cameraZ, grid.x(slot), grid.z(slot))) {
			add(grid.x(slot), grid.y(slot), grid.z(slot));
		}
	}

	private int bit(int cellX, int cellY, int cellZ) {
		return (cellZ * side + cellX) * height + cellY;
	}

	void add(int x, int y, int z) {
		int bit = bit(x - this.x, y - this.y, z - this.z);
		bits[bit >> 6] |= 1L << bit;
		additions++;
	}

	int additions() {
		return additions;
	}

	boolean contains(int x, int y, int z) {
		int cellX = x - this.x;
		int cellY = y - this.y;
		int cellZ = z - this.z;
		boolean isInside = cellX >= 0 && cellX < side && cellZ >= 0 && cellZ < side && cellY >= 0 && cellY < height;
		return isInside && (bits[bit(cellX, cellY, cellZ) >> 6] >>> bit(cellX, cellY, cellZ) & 1) != 0;
	}

	/** Whether it has every section from the first one to the last one, along each axis. */
	boolean containsAll(int lowX, int lowY, int lowZ, int highX, int highY, int highZ) {
		for (int cellZ = lowZ; cellZ <= highZ; cellZ++) {
			for (int cellX = lowX; cellX <= highX; cellX++) {
				for (int cellY = lowY; cellY <= highY; cellY++) {
					if (!contains(cellX, cellY, cellZ)) {
						return false;
					}
				}
			}
		}
		return true;
	}

	/**
	 * Whether the blocks themselves are drawn wherever a run of {@link FarSight#runs} has faces, so that the shader would leave out all of
	 * them.
	 *
	 * @param at where the numbers of the run begin
	 * @param x of the corner that the places of the mesh are counted from, in the world
	 */
	boolean hides(int[] runs, int at, int x, int y, int z) {
		int first = runs[at];
		int second = runs[at + 1];
		int third = runs[at + 2];
		// Some sides belong to the block before their corner
		return containsAll(x + (first & 0xFFFF) - 1 >> 4, y + (first >>> 16) - 1 >> 4, z + (second & 0xFFFF) - 1 >> 4,
				x + (second >>> 16) >> 4, y + (third & 0xFFFF) >> 4, z + (third >>> 16) >> 4);
	}

	/** Whether there is nothing but blocks nearby around this section, up to so many others in each direction. */
	public boolean surrounds(int x, int y, int z, int reach) {
		int top = this.y + height - 1;
		return containsAll(x - reach, Math.clamp(y - reach, this.y, Math.max(top, this.y)), z - reach, x + reach,
				Math.clamp(y + reach, this.y, Math.max(top, this.y)), z + reach);
	}

	/** @return only those that are not further away from this section, neither over the ground nor upwards or downwards */
	public NearSections within(int sectionX, int sectionY, int sectionZ, int reach) {
		var some = new NearSections(x, y, z, side, height);
		int lowest = Math.max(0, sectionY - reach - y);
		int highest = Math.min(height - 1, sectionY + reach - y);
		for (int cell = 0; cell < side * side; cell++) {
			int awayX = x + cell % side - sectionX;
			int awayZ = z + cell / side - sectionZ;
			for (int i = lowest; awayX * awayX + awayZ * awayZ <= reach * reach && i <= highest; i++) {
				int bit = cell * height + i;
				some.bits[bit >> 6] |= bits[bit >> 6] & 1L << bit;
			}
		}
		return some;
	}

	int bytes() {
		return HEAD_BYTES + bits.length * Long.BYTES;
	}

	void write(ByteBuffer to, int at) {
		to.putInt(at, x).putInt(at + 4, y).putInt(at + 8, z);
		to.slice(at + HEAD_BYTES, bits.length * Long.BYTES).order(to.order()).asLongBuffer().put(bits);
	}
}
