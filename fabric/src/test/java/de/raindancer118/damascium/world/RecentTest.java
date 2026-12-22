package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Random;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

class RecentTest {
	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	/** May forget something at any time, but never gives another chunk, nor one from an earlier tick or from before the levels changed. */
	@Test
	void onlyKnowsWhatWasAskedForInThisTick() throws ReflectiveOperationException {
		var field = Unsafe.class.getDeclaredField("theUnsafe");
		field.setAccessible(true);
		var unsafe = (Unsafe) field.get(null);
		var random = new Random(118);
		var recent = new Recent();
		var asked = new HashMap<Long, LevelChunk>();
		long tick = 0;
		int known = 0;
		for (int i = 0; i < 400_000; i++) {
			long name = ChunkPos.asLong(random.nextInt(40) - 20, random.nextInt(40) - 20);
			int what = random.nextInt(1000);
			if (what == 0) {
				tick++;
				asked.clear();
			} else if (what == 1) {
				recent.forget();
				asked.clear();
			} else if (what < 300) {
				var chunk = (LevelChunk) unsafe.allocateInstance(LevelChunk.class);
				recent.put(name, chunk, tick);
				asked.put(name, chunk);
				assertSame(chunk, recent.get(name, tick));
			} else {
				var chunk = recent.get(name, tick);
				if (chunk != null) {
					known++;
					assertSame(asked.get(name), chunk);
				}
			}
		}
		assertTrue(known > 10_000, "only " + known);
	}
}
