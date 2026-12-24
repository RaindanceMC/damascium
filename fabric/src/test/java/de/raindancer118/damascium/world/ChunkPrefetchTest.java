package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.Collections;
import java.util.ConcurrentModificationException;
import java.util.List;
import java.util.Random;
import java.util.function.Function;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import org.junit.jupiter.api.Test;

class ChunkPrefetchTest {
	private static <T> ChunkPrefetch<T> ahead(List<T> list, Function<T, ChunkAccess> chunk, Random random) {
		return new ChunkPrefetch<>(list, list.iterator(), chunk, any -> random.nextInt(3) > 0, any -> {
		});
	}

	@Test
	void sameChunksInTheSameOrder() {
		var random = new Random(3);
		for (int count = 0; count < 70; count++) {
			var chunks = new ArrayList<ChunkAccess>();
			for (int i = 0; i < count; i++) {
				var chunk = Chunks.random(random, i, count, random.nextDouble());
				if (random.nextBoolean()) {
					chunk.getHeight(Heightmap.Types.WORLD_SURFACE, 0, 0);
				}
				chunks.add(chunk);
			}
			var known = chunks.stream().map(chunk -> chunk.hasPrimedHeightmap(Heightmap.Types.WORLD_SURFACE)).toList();
			var found = new ArrayList<ChunkAccess>();
			ahead(chunks, chunk -> chunk, random).forEachRemaining(found::add);
			assertEquals(chunks, found);
			assertEquals(known, chunks.stream().map(chunk -> chunk.hasPrimedHeightmap(Heightmap.Types.WORLD_SURFACE)).toList(),
					"it only reads");
		}
	}

	@Test
	void anEmptyListHasNoNext() {
		assertFalse(ahead(List.<ChunkAccess>of(), chunk -> chunk, new Random(1)).hasNext());
	}

	@Test
	void saysWhoseTurnItIs() {
		var random = new Random(6);
		var chunks = new ArrayList<ChunkAccess>();
		for (int i = 0; i < 100; i++) {
			chunks.add(Chunks.random(random, i, 0, 0.5));
		}
		var turns = new ArrayList<ChunkAccess>();
		var ahead = new ChunkPrefetch<ChunkAccess>(chunks, chunks.iterator(), chunk -> chunk, chunk -> chunk.getPos().x % 3 == 0,
				turns::add);
		for (int i = 0; i < chunks.size(); i++) {
			assertEquals((i + 2) / 3, turns.size());
			ahead.next();
		}
		assertEquals(chunks.stream().filter(chunk -> chunk.getPos().x % 3 == 0).toList(), turns);
	}

	/** Minecraft's own loop stops if somebody changes the list. */
	@Test
	void noticesChangesLikeMinecraft() {
		var chunks = new ArrayList<ChunkAccess>(Collections.nCopies(40, Chunks.random(new Random(4), 0, 0, 0.5)));
		var ahead = ahead(chunks, chunk -> chunk, new Random(5));
		ahead.next();
		chunks.removeLast();
		assertThrows(ConcurrentModificationException.class, ahead::next);
	}
}
