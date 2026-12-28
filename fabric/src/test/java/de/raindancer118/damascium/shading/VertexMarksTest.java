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

class VertexMarksTest {
	@AfterEach
	void tidyUp() {
		VertexMarks.entity(0);
		VertexMarks.item(0);
	}

	/** Whatever order the quads are drawn in, each one is drawn once and with the entity it was made for. */
	@Test
	void everyQuadKeepsItsEntity() {
		var random = new Random(118);
		for (int round = 0; round < 500; round++) {
			var entities = new ArrayList<Integer>();
			List<VertexMarks.Run> runs = null;
			int stamp = -1;
			int quads = 1 + random.nextInt(60);
			for (int quad = 0; quad < quads; quad++) {
				if (random.nextInt(4) == 0) {
					VertexMarks.entity(random.nextInt(4));
				}
				for (int corner = 0; corner < 4; corner++) {
					if (stamp != VertexMarks.stamp) {
						stamp = VertexMarks.stamp;
						runs = VertexMarks.add(runs, quad * 4 + corner);
					}
				}
				entities.add(VertexMarks.entity);
			}
			check(VertexMarks.byIndex(runs, 4, 6), entities);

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
				check(VertexMarks.byIndex(runs, indices.flip(), wide), order.stream().map(entities::get).toList());
			}
		}
	}

	/** @param entities of the quads in the order they are drawn */
	private static void check(List<VertexMarks.Run> runs, List<Integer> entities) {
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

	/** NoRisk copies whole items into a builder at once. The first faces of a pickaxe were missing in the hand of a player. */
	@Test
	void whatWasWrittenWithoutAWordIsDrawnAsWell() {
		VertexMarks.item(1);
		var runs = VertexMarks.add(null, 400);
		VertexMarks.item(2);
		runs = VertexMarks.add(runs, 480);
		assertEquals(List.of(0, 480), runs.stream().map(VertexMarks.Run::from).toList());
	}

	@Test
	void aChangeThatIsTakenBackMakesNoRun() {
		VertexMarks.entity(1);
		var runs = VertexMarks.add(null, 0);
		VertexMarks.entity(2);
		VertexMarks.entity(1);
		assertEquals(1, VertexMarks.add(runs, 4).size());
	}
}
