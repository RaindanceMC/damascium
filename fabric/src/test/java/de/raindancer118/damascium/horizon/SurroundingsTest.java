package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;

class SurroundingsTest {
	private static final int RADIUS = 5;
	private static final long SECOND = 1_000_000_000L;

	private final LongOpenHashSet there = new LongOpenHashSet();
	private final Surroundings surroundings = new Surroundings();
	private long now = -3 * SECOND;

	private void load(ChunkPos around, int radius) {
		ChunkPos.rangeClosed(around, radius).forEach(chunk -> there.add(chunk.toLong()));
	}

	private boolean look(ChunkPos place) {
		return surroundings.areHere(now, place, RADIUS, (x, z) -> there.contains(ChunkPos.asLong(x, z)));
	}

	@Test
	void farTerrainStaysUntilAllChunksHadTimeToBeBuilt() {
		var place = new ChunkPos(40, -7);
		assertFalse(look(place));
		load(place, RADIUS - 1);
		now += 5 * SECOND;
		assertFalse(look(place));
		load(place, RADIUS);
		now += SECOND / 100;
		assertFalse(look(place));
		now += SECOND + 1;
		assertTrue(look(place));
	}

	@Test
	void walkingOnChangesNothingButAJumpDoes() {
		var place = new ChunkPos(0, 0);
		load(place, RADIUS + 3);
		assertFalse(look(place));
		now += SECOND + 1;
		assertTrue(look(place));
		assertTrue(look(new ChunkPos(2, 1)));
		assertFalse(look(new ChunkPos(300, 1)));
		// Back again, where some may not be built any more
		assertFalse(look(place));
		now += SECOND + 1;
		assertTrue(look(place));
	}

	/** They are farther away than the server sends anything. */
	@Test
	void cornersDoNotCount() {
		var place = new ChunkPos(0, 0);
		ChunkPos.rangeClosed(place, RADIUS).filter(chunk -> chunk.x * chunk.x + chunk.z * chunk.z <= RADIUS * RADIUS)
				.forEach(chunk -> there.add(chunk.toLong()));
		look(place);
		now += SECOND + 1;
		assertTrue(look(place));
	}
}
