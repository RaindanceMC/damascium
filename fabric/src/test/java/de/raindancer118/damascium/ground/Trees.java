package de.raindancer118.damascium.ground;

/** For tests elsewhere, which cannot build a shape. */
public final class Trees {
	private Trees() {}

	/** @return a trunk of two blocks with a round crown on it */
	public static TreeShape round(int radius, int height) {
		var shape = new TreeShape.Builder().log(0, 0, 0);
		for (int z = -radius; z <= radius; z++) {
			for (int x = -radius; x <= radius; x++) {
				if (x * x + z * z <= radius * radius) {
					shape.leaf(x, 2, z).leaf(x, height - 1, z);
				}
			}
		}
		return shape.build();
	}
}
