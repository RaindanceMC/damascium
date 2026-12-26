package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.horizon.Explorer.Progress;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;

class ExplorerTest {
	private static final int REACH = 512;
	private static final ChunkPos PLAYER = new ChunkPos(-3, 70);

	/** Makes a chunk whenever the test says so. */
	private static final class World implements Explorer.Maker {
		final List<ChunkPos> asked = new ArrayList<>();
		final List<Runnable> ends = new ArrayList<>();
		boolean isOpen = true;
		int mostAtOnce = 32;

		@Override
		public boolean isOpen() {
			return isOpen;
		}

		@Override
		public int mostAtOnce(ChunkPos player) {
			return mostAtOnce;
		}

		@Override
		public void get(ChunkPos pos, Consumer<ChunkBlocks> listener, Runnable end) {
			asked.add(pos);
			ends.add(end);
		}

		void makeAll(Set<ChunkPos> known) {
			known.addAll(asked);
			var all = List.copyOf(ends);
			ends.clear();
			all.forEach(Runnable::run);
		}
	}

	private final World world = new World();
	private final Explorer explorer = new Explorer(world, REACH);
	private final Set<ChunkPos> known = new HashSet<>();
	private int looks;
	private int tiles;

	private Progress advance(ChunkPos player) {
		return explorer.advance(player, pos -> {
			looks++;
			return known.contains(pos);
		}, tile -> tiles++);
	}

	private int exploreAll(ChunkPos player) {
		int steps = 0;
		while (advance(player) != Progress.DONE) {
			world.makeAll(known);
			assertTrue(steps++ < 10_000);
		}
		return steps;
	}

	/** Gentle means gentle to the processor as well, not only to the graphics card. */
	@Test
	void gentleExploresLittleAtOnce() {
		int most = RealChunks.mostAtOnce(1, false);
		assertTrue(RealChunks.mostAtOnce(0, false) * 4 <= most);
		assertEquals(RealChunks.mostAtOnce(0, false), RealChunks.mostAtOnce(0, true));
		assertTrue(RealChunks.mostAtOnce(1, true) < most);
		assertEquals(most, RealChunks.mostAtOnce(2, false));
	}

	@Test
	void makesEverythingInReachOnce() {
		exploreAll(PLAYER);
		assertEquals(world.asked.size(), new HashSet<>(world.asked).size());
		assertTrue(world.asked.size() > 3.1 * 32 * 32 && world.asked.size() < 3.8 * 32 * 32, world.asked.size() + " chunks");
		assertTrue(world.asked.subList(0, 16).stream().allMatch(pos -> pos.getChessboardDistance(PLAYER) <= 4));
	}

	/** Otherwise every tile would be put together, stored and drawn sixteen times. */
	@Test
	void theChunksOfATileComeTogether() {
		known.add(PLAYER);
		exploreAll(PLAYER);
		assertEquals((world.asked.size() + 1) / 16, tiles);
	}

	/** The player goes on while they are on their way. */
	@Test
	void asksNobodyTwice() {
		advance(PLAYER);
		advance(new ChunkPos(PLAYER.x + 9, PLAYER.z));
		advance(new ChunkPos(PLAYER.x + 18, PLAYER.z));
		assertEquals(world.asked.size(), new HashSet<>(world.asked).size());
	}

	@Test
	void waitsForItsChunksAndForTheServer() {
		world.mostAtOnce = 0;
		assertEquals(Progress.WAITS, advance(PLAYER));
		assertTrue(world.asked.isEmpty());
		world.mostAtOnce = 32;
		assertEquals(Progress.WAITS, advance(PLAYER));
		int first = world.asked.size();
		assertEquals(Progress.WAITS, advance(PLAYER));
		assertEquals(first, world.asked.size());
	}

	/** The world only closes once nobody asks it for more. */
	@Test
	void stopsWhenTheWorldCloses() {
		advance(PLAYER);
		int first = world.asked.size();
		world.isOpen = false;
		world.makeAll(known);
		assertEquals(Progress.DONE, advance(PLAYER));
		assertEquals(first, world.asked.size());
	}

	/** Others wait for the same thread, and it has to read a tile from the disk to know its chunks. */
	@Test
	void looksAtFewTilesAtATime() {
		for (int x = -100; x < 100; x++) {
			for (int z = -100; z < 200; z++) {
				known.add(new ChunkPos(x, z));
			}
		}
		assertEquals(Progress.GOES_ON, advance(PLAYER));
		assertTrue(looks <= 16 * 16, looks + " chunks at once");
	}

	@Test
	void neverLooksAgainWhereEverythingIsKnown() {
		exploreAll(PLAYER);
		exploreAll(new ChunkPos(PLAYER.x + 9, PLAYER.z));
		looks = 0;
		exploreAll(new ChunkPos(PLAYER.x + 18, PLAYER.z));
		// Of about 3500 chunks in reach
		assertTrue(looks < 1500, looks + " looks");
	}
}
