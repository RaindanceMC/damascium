package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;

class ViewEdgesTest {
	private interface Difference {
		void find(ChunkTrackingView.Positioned from, ChunkTrackingView.Positioned to, List<String> result);
	}

	/** The same chunks in the same order. */
	@Test
	void findsWhatMinecraftFinds() {
		Difference theirs = (from, to, result) -> ChunkTrackingView.difference(from, to, chunk -> result.add("come " + chunk),
				chunk -> result.add("go " + chunk));
		Difference ours = (from, to, result) -> ViewEdges.difference(from, to, chunk -> result.add("come " + chunk),
				chunk -> result.add("go " + chunk));
		var random = new Random(118);
		for (int i = 0; i < 4000; i++) {
			int before = 2 + random.nextInt(i % 100 == 0 ? 127 : 20);
			int after = random.nextInt(3) > 0 ? before : 2 + random.nextInt(20);
			int steps = random.nextInt(4) == 0 ? 30 : 1;
			var from = new ChunkTrackingView.Positioned(new ChunkPos(random.nextInt(40) - 20, random.nextInt(40) - 20), before);
			var to = new ChunkTrackingView.Positioned(new ChunkPos(from.center().x() + random.nextInt(2 * steps + 1) - steps,
					from.center().z() + random.nextInt(2 * steps + 1) - steps), after);
			if (from.squareIntersects(to)) {
				var expected = new ArrayList<String>();
				var found = new ArrayList<String>();
				theirs.find(from, to, expected);
				ours.find(from, to, found);
				assertEquals(expected, found, from + " to " + to);
			}
		}
	}
}
