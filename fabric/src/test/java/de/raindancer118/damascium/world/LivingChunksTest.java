package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;
import net.minecraft.Util;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import org.junit.jupiter.api.Test;

/** Against Minecraft's own way: shuffle all of them, then ask each one whether somebody is close. */
class LivingChunksTest {
	private static boolean isNear(ChunkPos chunk, int[] cells) {
		return IntStream.range(0, cells.length / 2)
				.anyMatch(i -> Math.max(Math.abs(chunk.x - cells[2 * i]), Math.abs(chunk.z - cells[2 * i + 1])) <= 8);
	}

	@Test
	void comesToTheSameChunksInTheSameOrder() {
		var turns = new LivingChunks();
		for (int seed = 0; seed < 400; seed++) {
			var random = new Random(seed);
			int size = random.nextInt(4) == 0 ? random.nextInt(4) : random.nextInt(3000);
			int middle = random.nextInt(-1_875_000, 1_875_000);
			var all = new ArrayList<ChunkPos>();
			int[] xs = new int[size + random.nextInt(9)];
			int[] zs = new int[xs.length];
			for (int i = 0; i < size; i++) {
				all.add(new ChunkPos(xs[i] = middle + random.nextInt(60), zs[i] = random.nextInt(60) - middle));
			}
			int[] cells = new int[2 * random.nextInt(5)];
			for (int i = 0; i < cells.length; i++) {
				cells[i] = (i % 2 == 0 ? middle : -middle) + random.nextInt(-10, 70);
			}
			RandomSource theirs = seed % 5 == 0 ? new XoroshiroRandomSource(seed) : new LegacyRandomSource(seed);
			RandomSource ours = seed % 5 == 0 ? new XoroshiroRandomSource(seed) : new LegacyRandomSource(seed);
			for (int tick = 0; tick < 3; tick++) {
				var shuffled = new ArrayList<>(all);
				Util.shuffle(shuffled, theirs);
				shuffled.removeIf(chunk -> !isNear(chunk, cells));
				turns.findCandidates(size, xs, zs, cells);
				assertEquals(shuffled, turns.shuffle(all, ours), "seed " + seed);
				assertEquals(theirs.nextLong(), ours.nextLong(), "seed " + seed);
			}
		}
	}

	/** The cell of a player and eight more in each direction hold every chunk whose middle is closer than 128 blocks. */
	@Test
	void eightChunksAreEnough() {
		var random = new Random(3);
		int least = 9;
		for (int i = 0; i < 1_000_000; i++) {
			double x = random.nextInt(4) == 0 ? random.nextInt(-300, 300) : random.nextDouble(-300, 300);
			int chunk = random.nextInt(-30, 30);
			int away = Math.abs(chunk - PlayerProximity.chunkCoord(x));
			if (PlayerProximity.isClose(chunk, 0, x, 8)) {
				assertTrue(away <= 8, x + " and " + chunk);
			} else {
				least = Math.min(least, away);
			}
		}
		assertEquals(8, least);
	}

	/** How long it takes with many chunks. Only with -Dreach.time=true. */
	@Test
	void time() {
		if (!Boolean.getBoolean("reach.time")) {
			return;
		}
		for (int far : new int[] {10, 32, 64, 128}) {
			int side = 2 * far + 1;
			int[] xs = new int[side * side];
			int[] zs = new int[xs.length];
			var all = new ArrayList<ChunkPos>();
			for (int i = 0; i < xs.length; i++) {
				all.add(new ChunkPos(xs[i] = i % side, zs[i] = i / side));
			}
			int[] cells = {far, far};
			var random = new LegacyRandomSource(1);
			var turns = new LivingChunks();
			long[] took = new long[2];
			int rounds = 20_000_000 / all.size();
			for (int i = 0; i < 2 * rounds; i++) {
				long start = System.nanoTime();
				turns.findCandidates(all.size(), xs, zs, cells);
				turns.shuffle(all, random);
				long half = System.nanoTime();
				var list = new ArrayList<>(all);
				Util.shuffle(list, random);
				List<ChunkPos> near = new ArrayList<>();
				for (var chunk : list) {
					if (PlayerProximity.isClose(chunk.x, chunk.z, 16 * far, 16 * far)) {
						near.add(chunk);
					}
				}
				if (i >= rounds) {
					took[0] += half - start;
					took[1] += System.nanoTime() - half;
				}
			}
			System.out.println("REACH turns %3d chunks far: %.1f us, all of them %.1f us".formatted(far, took[0] / 1e3 / rounds,
					took[1] / 1e3 / rounds));
		}
	}
}
