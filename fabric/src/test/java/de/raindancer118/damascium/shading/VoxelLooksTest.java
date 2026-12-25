package de.raindancer118.damascium.shading;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class VoxelLooksTest {
	/** The pixels at the end of a row belong to nobody if they are too few for six sides. */
	@Test
	void onlyWholeLooksHaveRoom() {
		assertEquals(32 * 256, VoxelLooks.room(192, 256));
		assertEquals(170 * 256, VoxelLooks.room(1024, 256));
		assertEquals(0, VoxelLooks.room(5, 256));
	}

	/** The image with the numbers has 16 bits for each block. */
	@Test
	void numbersFitIntoTheirImage() {
		assertEquals(1 << 16, VoxelLooks.room(6 * 1024, 1024));
	}
}
