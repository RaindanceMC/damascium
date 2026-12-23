package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class DrawsTest {
	private int quiet, loud;

	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	/** What Minecraft does first for every kind of mob. */
	private static BlockPos draw(ChunkAccess chunk, LegacyRandomSource random) {
		int x = chunk.getPos().getMinBlockX() + random.nextInt(16);
		int z = chunk.getPos().getMinBlockZ() + random.nextInt(16);
		int top = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) + 1;
		return new BlockPos(x, Mth.randomBetweenInclusive(random, chunk.getMinBuildHeight(), top), z);
	}

	private static boolean isQuiet(ChunkAccess chunk, BlockPos pos) {
		return pos.getY() < chunk.getMinBuildHeight() + 1 || chunk.getBlockState(pos).isRedstoneConductor(chunk, pos);
	}

	private void play(Draws draws, ChunkAccess chunk, LegacyRandomSource theirs, LegacyRandomSource ours, Random random) {
		draws.begin();
		for (int kinds = random.nextInt(12); kinds > 0; kinds--) {
			long before = ours.seed.get();
			var pos = draw(chunk, theirs);
			boolean isQuiet = isQuiet(chunk, pos);
			assertEquals(isQuiet, draws.skip(chunk, ours));
			if (isQuiet) {
				quiet++;
			} else {
				loud++;
				assertEquals(before, ours.seed.get(), "it is Minecraft's turn, and it has to draw the same place");
				assertEquals(pos, draw(chunk, ours));
				chunk.setBlockState(pos, random.nextBoolean() ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), false);
				assertEquals(theirs.nextFloat(), ours.nextFloat());
			}
			assertEquals(theirs.seed.get(), ours.seed.get());
			if (random.nextInt(5) == 0) {
				// Somebody in between
				assertEquals(theirs.nextInt(7), ours.nextInt(7));
			}
		}
	}

	@Test
	void sameAsMinecraft() {
		var random = new Random(12);
		for (int round = 0; round < 60; round++) {
			int x = random.nextInt(2000) - 1000;
			int z = random.nextInt(2000) - 1000;
			// Caves come by themselves, play digs them
			var chunk = round % 2 == 0 ? Chunks.random(random, x, z, random.nextDouble()) : Chunks.full(Blocks.STONE.defaultBlockState(), x, z);
			var draws = new Draws();
			long seed = random.nextLong();
			var theirs = new LegacyRandomSource(seed);
			var ours = new LegacyRandomSource(seed);
			for (int tick = 0; tick < 200; tick++) {
				play(draws, chunk, theirs, ours, random);
			}
		}
		assertTrue(quiet > 5000 && loud > 5000, quiet + " and " + loud);
	}

	@Test
	void solidGroundIsQuietAndAirIsNot() {
		var random = new LegacyRandomSource(5);
		var stone = Chunks.full(Blocks.STONE.defaultBlockState(), 0, 0);
		var draws = new Draws();
		int loud = 0;
		for (int i = 0; i < 1000; i++) {
			draws.begin();
			if (!draws.skip(stone, random)) {
				// Right above the ground
				assertEquals(stone.getMaxBuildHeight(), draw(stone, random).getY());
				loud++;
			}
		}
		assertTrue(loud > 0 && loud < 50, loud + " above the ground");
		var water = Chunks.full(Blocks.WATER.defaultBlockState(), 0, 0);
		draws.begin();
		assertFalse(draws.skip(water, new LegacyRandomSource(1)));
	}

	@Test
	void aChunkIsAskedAnewWhenItsTurnBegins() {
		var chunk = Chunks.full(Blocks.STONE.defaultBlockState(), 0, 0);
		var draws = new Draws();
		long seed = 0;
		for (; ; seed++) {
			var random = new LegacyRandomSource(seed);
			draws.begin();
			if (draws.skip(chunk, random)) {
				break;
			}
		}
		var random = new LegacyRandomSource(seed);
		var pos = draw(chunk, random);
		chunk.setBlockState(pos, Blocks.WATER.defaultBlockState(), false);
		draws.begin();
		assertFalse(draws.skip(chunk, new LegacyRandomSource(seed)));
	}
}
