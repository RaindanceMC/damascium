package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.junit.jupiter.api.Test;

/** When a section counts a fluid is not the same in all versions. */
class RandomTickFluidsTest {
	@Test
	void hearsOfEveryChange() {
		var random = new Random(26);
		var wet = Chunks.ALL.stream().filter(state -> !state.getFluidState().isEmpty()).toList();
		int changes = 0;
		for (int round = 0; round < 40; round++) {
			// One block decides for the whole section
			var section = Chunks.full(Chunks.ALL.get(0), 0, 0).getSections()[2];
			var ticking = new RandomTickSections(new LevelChunkSection[] {section});
			boolean before = section.isRandomlyTicking();
			for (int i = 0; i < 2000; i++) {
				var from = i % 2 == 0 ? wet : Chunks.ALL;
				section.setBlockState(1, 2, 3, from.get(random.nextInt(from.size())), false);
				boolean now = section.isRandomlyTicking();
				// Not ticksRandomly, which counts ticks and would ask again after some of them
				assertEquals(now, (ticking.bits() & 1) != 0, () -> section.getBlockState(1, 2, 3).toString());
				changes += now != before ? 1 : 0;
				before = now;
			}
		}
		assertTrue(changes > 1000, changes + " changes");
	}
}
