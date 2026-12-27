package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.BitSet;
import java.util.Random;
import org.junit.jupiter.api.Test;

class FarTerrainTest {
	/** The blocks of water are in any order, so a side may begin before the one that comes before it. */
	@Test
	void everyBlockWithAVisibleSideIsDrawn() {
		var random = new Random(26);
		for (int round = 0; round < 2000; round++) {
			var mesh = new FarTerrain.Mesh(false);
			int visible = random.nextInt(1 << FarPacking.SIDES);
			var expected = new BitSet();
			for (int side = 0; side < FarPacking.SIDES; side++) {
				if (random.nextInt(4) > 0) {
					mesh.begins[side] = random.nextInt(20);
					mesh.ends[side] = mesh.begins[side] + 1 + random.nextInt(5);
					expected.set(mesh.begins[side], (visible >> side & 1) != 0 ? mesh.ends[side] : mesh.begins[side]);
				}
			}
			var drawn = new BitSet();
			for (int begin = mesh.nextBegin(visible, 0); begin != Integer.MAX_VALUE;) {
				int end = mesh.endFrom(visible, begin);
				drawn.set(begin, end);
				begin = mesh.nextBegin(visible, end);
			}
			assertEquals(expected, drawn);
		}
	}
}
