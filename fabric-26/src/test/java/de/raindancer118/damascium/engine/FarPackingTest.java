package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class FarPackingTest {
	private static final int OPAQUE = 0xFF000000;

	private final FarFaces faces = new FarFaces();
	private FarPacking packing;
	private final FarTerrain.Mesh mesh = new FarTerrain.Mesh(false);

	@AfterEach
	void free() {
		packing.free();
	}

	private void pack() {
		packing = new FarPacking(faces);
		packing.describe(mesh);
	}

	/** Every face of a side has to be between its first and its last block, or it would be missing from there. */
	@Test
	void everyFaceIsInTheRangeOfItsSide() {
		for (int side = 0; side < 6; side++) {
			for (int i = 0; i < 10 + 40 * side; i++) {
				faces.add(side, 7 * i % 256, i % 50, 11 * i % 256, 1 + i % 3, 1 + i % 5, 0xF0, 2, OPAQUE | i, 0, 0);
			}
		}
		pack();
		var found = new int[6];
		for (int entry = 0; entry < packing.count; entry++) {
			int side = packing.places.getInt(entry * FarPacking.PLACE_BYTES + 8) >>> 29;
			if (side < 6) {
				found[side]++;
				int block = entry / Quads.BLOCK;
				assertTrue(mesh.begins[side] <= block && block < mesh.ends[side], () -> "Side " + side + " in block " + block);
			}
		}
		assertArrayEquals(new int[] {10, 50, 90, 130, 170, 210}, found);
		assertTrue(mesh.ends[FarFaces.DOWN] <= 1);
	}

	@Test
	void whatBlendsStaysInItsOrder() {
		for (int i = 0; i < 100; i++) {
			faces.add(i % 2 == 0 ? FarFaces.UP : FarFaces.NORTH, 200 - i, 5, i, 1, 1, 0xF0, 12, 0x80000000 | i, 0, 0);
		}
		pack();
		for (int i = 0; i < 100; i++) {
			assertEquals(0x80000000 | i, packing.places.getInt(i * FarPacking.PLACE_BYTES + 12));
		}
		assertEquals(0, mesh.begins[FarFaces.UP]);
		assertEquals(4, mesh.ends[FarFaces.UP]);
		assertEquals(0, mesh.ends[FarFaces.EAST]);
	}

	@Test
	void theBoxIsAroundAllFaces() {
		faces.add(FarFaces.UP, 3, 70, 5, 20, 30, 0xF0, 2, OPAQUE, 0, 0);
		faces.add(FarFaces.WEST, 1, 40, 8, 4, 9, 0xF0, 2, OPAQUE, 0, 0);
		pack();
		assertArrayEquals(new int[] {1, 40, 5}, mesh.low);
		assertArrayEquals(new int[] {23, 70, 35}, mesh.high);
	}

	@Test
	void theLastNumberSaysTextureAndEdges() {
		faces.add(FarFaces.UP, 3, 70, 5, 2, 3, 0xF0, 2, OPAQUE | 0x123456, 77, 0xA5);
		pack();
		assertEquals(77 | 0xA5 << 16, packing.looks.getInt(0));
		assertEquals(OPAQUE | 0x123456, packing.places.getInt(12));
	}
}
