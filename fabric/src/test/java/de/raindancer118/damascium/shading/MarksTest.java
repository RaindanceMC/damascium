package de.raindancer118.damascium.shading;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class MarksTest {
	@AfterEach
	void tidyUp() {
		Marks.entity(0);
		Marks.item(0);
	}

	/** Whatever order the quads are drawn in, each one is drawn once and with the entity it was made for. */
	@Test
	void everyQuadKeepsItsEntity() {
		var random = new Random(118);
		for (int round = 0; round < 500; round++) {
			var entities = new ArrayList<Integer>();
			List<Marks.Run> runs = null;
			int stamp = -1;
			int quads = 1 + random.nextInt(60);
			for (int quad = 0; quad < quads; quad++) {
				if (random.nextInt(4) == 0) {
					Marks.entity(random.nextInt(4));
				}
				for (int corner = 0; corner < 4; corner++) {
					if (stamp != Marks.stamp) {
						stamp = Marks.stamp;
						runs = Marks.add(runs, quad * 4 + corner);
					}
				}
				entities.add(Marks.entity);
			}
			check(Marks.byIndex(runs, 4, 6), entities);

			var order = new ArrayList<Integer>();
			for (int quad = 0; quad < quads; quad++) {
				order.add(quad);
			}
			Collections.shuffle(order, random);
			for (boolean wide : new boolean[] {false, true}) {
				var indices = ByteBuffer.allocateDirect(quads * 6 * (wide ? 4 : 2)).order(ByteOrder.nativeOrder());
				for (int quad : order) {
					for (int corner : new int[] {0, 1, 2, 2, 3, 0}) {
						if (wide) {
							indices.putInt(quad * 4 + corner);
						} else {
							indices.putShort((short) (quad * 4 + corner));
						}
					}
				}
				check(Marks.byIndex(runs, indices.flip(), wide), order.stream().map(entities::get).toList());
			}
		}
	}

	/** @param entities of the quads in the order they are drawn */
	private static void check(List<Marks.Run> runs, List<Integer> entities) {
		assertEquals(0, runs.getFirst().from());
		int run = 0;
		for (int quad = 0; quad < entities.size(); quad++) {
			while (run + 1 < runs.size() && runs.get(run + 1).from() <= quad * 6) {
				run++;
				assertEquals(0, runs.get(run).from() % 6);
			}
			assertEquals(entities.get(quad), runs.get(run).entity());
		}
	}

	@Test
	void aChangeThatIsTakenBackMakesNoRun() {
		Marks.entity(1);
		var runs = Marks.add(null, 0);
		Marks.entity(2);
		Marks.entity(1);
		assertEquals(1, Marks.add(runs, 4).size());
	}
}
