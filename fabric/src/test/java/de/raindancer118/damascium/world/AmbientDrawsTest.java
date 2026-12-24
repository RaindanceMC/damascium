package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.SingleThreadedRandomSource;
import org.junit.jupiter.api.Test;

class AmbientDrawsTest {
	private static final int SIDE = 6;

	/** The first thing that Minecraft does for each of its places. */
	private static BlockPos draw(RandomSource random, BlockPos from, int reach) {
		int x = from.getX() + random.nextInt(reach) - random.nextInt(reach);
		int y = from.getY() + random.nextInt(reach) - random.nextInt(reach);
		int z = from.getZ() + random.nextInt(reach) - random.nextInt(reach);
		return new BlockPos(x, y, z);
	}

	private static boolean hasMethod(Block block) {
		try {
			return block.getClass().getMethod("animateTick", BlockState.class, Level.class, BlockPos.class, RandomSource.class)
					.getDeclaringClass() != Block.class;
		} catch (NoSuchMethodException impossible) {
			throw new AssertionError(impossible);
		}
	}

	private static boolean stirs(BlockState state) {
		return hasMethod(state.getBlock()) || !state.getFluidState().isEmpty();
	}

	@Test
	void everyBlockIsKnown() {
		int some = 0;
		for (var state : Chunks.ALL) {
			assertEquals(stirs(state), (BlockKinds.of(state) & (BlockKinds.STIRS | BlockKinds.FLUID)) != 0, state.toString());
			some += stirs(state) ? 1 : 0;
		}
		assertTrue(some > 1000 && some < Chunks.ALL.size() / 2, some + " of " + Chunks.ALL.size());
		assertTrue(stirs(Blocks.TORCH.defaultBlockState()) && stirs(Blocks.LAVA.defaultBlockState()));
		assertFalse(stirs(Blocks.STONE.defaultBlockState()) || stirs(Blocks.AIR.defaultBlockState()));
	}

	@Test
	void sameAsMinecraft() {
		var random = new Random(35);
		int quiet = 0;
		int loud = 0;
		for (int round = 0; round < 40; round++) {
			var chunks = new ChunkAccess[SIDE * SIDE];
			for (int i = 0; i < chunks.length; i++) {
				chunks[i] = random.nextInt(4) == 0 ? Chunks.full(Blocks.STONE.defaultBlockState(), i % SIDE - 3, i / SIDE - 3)
						: Chunks.random(random, i % SIDE - 3, i / SIDE - 3, random.nextDouble());
			}
			AmbientDraws.Chunks world = (x, z) -> chunks[(z + 3) * SIDE + x + 3];
			var draws = new AmbientDraws(Chunks.HEIGHT, world);
			long seed = random.nextLong();
			var theirs = new LegacyRandomSource(seed);
			var ours = new LegacyRandomSource(seed);
			for (int i = 0; i < 5000; i++) {
				// Now and then somebody stands at the bottom or at the top of the world
				var from = new BlockPos(random.nextInt(32) - 16, random.nextInt(140) - 50, random.nextInt(32) - 16);
				int reach = i % 2 == 0 ? 16 : 32;
				long before = ours.seed.get();
				var pos = draw(theirs, from, reach);
				boolean isOutside = Chunks.HEIGHT.isOutsideBuildHeight(pos);
				boolean isQuiet = isOutside || !stirs(world.at(pos.getX() >> 4, pos.getZ() >> 4).getBlockState(pos));
				boolean isSkipped = draws.skip(ours, from.getX(), from.getY(), from.getZ(), reach);
				if (isSkipped) {
					assertTrue(isQuiet, "something happens at " + pos);
					quiet++;
				} else {
					assertEquals(before, ours.seed.get(), "it is Minecraft's turn, and it has to draw the same place");
					assertEquals(pos, draw(ours, from, reach));
					loud += isQuiet ? 0 : 1;
				}
				assertEquals(theirs.seed.get(), ours.seed.get());
			}
		}
		assertTrue(quiet > 50_000 && loud > 10_000, quiet + " and " + loud);
	}

	@Test
	void stoneAndAirAreSkippedEveryTime() {
		var random = new LegacyRandomSource(7);
		for (var block : new Block[] {Blocks.STONE, Blocks.AIR}) {
			var draws = new AmbientDraws(Chunks.HEIGHT, (x, z) -> Chunks.full(block.defaultBlockState(), x, z));
			for (int i = 0; i < 100; i++) {
				assertTrue(draws.skip(random, 0, 0, 0, 16));
			}
		}
	}

	/** In every section, and in the air above and below the world as well. */
	@Test
	void particlesInTheAirStayWithMinecraft() {
		for (int floating = -2; floating < Chunks.HEIGHT.getSectionsCount() + 2; floating++) {
			int only = floating;
			var draws = new AmbientDraws(Chunks.HEIGHT, new AmbientDraws.Chunks() {
				@Override
				public ChunkAccess at(int x, int z) {
					return Chunks.full(Blocks.AIR.defaultBlockState(), x, z);
				}

				@Override
				public boolean mayHaveParticles(ChunkAccess chunk, int section) {
					return section == only;
				}
			});
			var random = new LegacyRandomSource(floating);
			var copy = new LegacyRandomSource(0);
			var from = new BlockPos(0, (floating - Chunks.HEIGHT.getSectionIndex(0) << 4) + 8, 0);
			for (int i = 0; i < 100; i++) {
				long before = random.seed.get();
				copy.seed.set(before);
				boolean isFloating = Chunks.HEIGHT.getSectionIndex(draw(copy, from, 16).getY()) == floating;
				assertEquals(!isFloating, draws.skip(random, from.getX(), from.getY(), from.getZ(), 16));
				assertEquals(isFloating ? before : copy.seed.get(), random.seed.get());
				random.seed.set(copy.seed.get());
			}
		}
	}

	@Test
	void anotherGeneratorStaysWithMinecraft() {
		var draws = new AmbientDraws(Chunks.HEIGHT, (x, z) -> Chunks.full(Blocks.STONE.defaultBlockState(), x, z));
		assertFalse(draws.skip(new SingleThreadedRandomSource(1), 0, 0, 0, 16));
	}
}
