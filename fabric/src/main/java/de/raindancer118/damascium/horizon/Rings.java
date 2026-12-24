package de.raindancer118.damascium.horizon;

/** Goes through all squares around one of them, those next to it first. */
final class Rings {
	/** After the last one. */
	static final long END = Long.MIN_VALUE;

	private final int x;
	private final int z;
	private final int last;
	private int ring;
	private int step;

	/** @param last the ring to end with, 0 for nothing but the square in the middle */
	Rings(int x, int z, int last) {
		this.x = x;
		this.z = z;
		this.last = last;
	}

	/** @return in which ring the next one is */
	int ring() {
		return ring;
	}

	/** @return the tile of level 0, or {@link #END} */
	long next() {
		if (ring > last) {
			return END;
		}
		int length = Math.max(1, 2 * ring);
		int along = step % length;
		long tile = switch (step / length) {
			case 0 -> TileKey.of(0, x - ring + along, z - ring);
			case 1 -> TileKey.of(0, x + ring, z - ring + along);
			case 2 -> TileKey.of(0, x + ring - along, z + ring);
			default -> TileKey.of(0, x - ring, z + ring - along);
		};
		if (++step >= 8 * ring) {
			ring++;
			step = 0;
		}
		return tile;
	}
}
