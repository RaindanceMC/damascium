package de.raindancer118.damascium.world;

import de.raindancer118.damascium.ForeignMixins;
import java.io.Serializable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.BitStorage;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;

/**
 * Draws the next positions in a chunk at which Minecraft would try to spawn mobs, and skips those where nothing happens. Their blocks lie
 * all over the memory, and nearly all of them are stone. Drawing several positions at once lets the processor load their blocks at the same
 * time. Theorem 12 of docs/proof/world.md.
 */
public final class SpawnDraws {
	/** Minecraft draws one position for each category of mobs, and it has seven that spawn on their own. */
	private static final int MAX_DRAWS = 8;

	/** Implemented by {@code NaturalSpawner.SpawnState}. */
	public interface Holder {
		SpawnDraws damascium$spawnDraws();
	}

	/** Only there to get the name of a method, which differs between the loaders. */
	private interface SpawnCategoryForChunk extends Serializable {
		void accept(MobCategory category, ServerLevel level, LevelChunk chunk, NaturalSpawner.SpawnPredicate filter,
				NaturalSpawner.AfterSpawnCallback callback);
	}

	/** Whether no other mod changes how Minecraft draws a position and what it asks there. */
	private static final class Vanilla {
		static final boolean IS_UNCHANGED = !ForeignMixins.isChanged(NaturalSpawner.class,
				ForeignMixins.name((SpawnCategoryForChunk) NaturalSpawner::spawnCategoryForChunk));
	}

	/** The state of the generator before each draw, and after the last one. */
	private final long[] states = new long[MAX_DRAWS + 1];
	/** The positions: x and z within the chunk, y in the world. */
	private final int[] xs = new int[MAX_DRAWS];
	private final int[] ys = new int[MAX_DRAWS];
	private final int[] zs = new int[MAX_DRAWS];
	/** Whether nothing happens there. */
	private final boolean[] isQuiet = new boolean[MAX_DRAWS];
	/** How many draws are known, and which of them is next. */
	private int count;
	private int next;
	/** How many positions Minecraft has drawn in this chunk, and how many in the last one. */
	private int draws;
	private int expectedDraws = MAX_DRAWS;

	/** Scratch memory of {@link #drawAhead}. */
	private long state;
	@SuppressWarnings("unchecked")
	private final PalettedContainer<BlockState>[] containers = new PalettedContainer[MAX_DRAWS];
	private final BitStorage[] storages = new BitStorage[MAX_DRAWS];
	private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
	/** Receives everything that was only read for the cache, so that the JIT cannot remove the reads. */
	int sink;

	/** Like {@link #skip(ChunkAccess, LegacyRandomSource)}, for any generator. */
	public static boolean skipIfQuiet(SpawnDraws draws, LevelChunk chunk, RandomSource random) {
		return Vanilla.IS_UNCHANGED && random.getClass() == LegacyRandomSource.class && draws.skip(chunk, (LegacyRandomSource) random);
	}

	/** Has to be called before the first position of every chunk. */
	public void beginChunk() {
		if (draws > 0) {
			expectedDraws = draws;
		}
		draws = 0;
		clear();
	}

	private void clear() {
		count = 0;
		next = 0;
	}

	/**
	 * Skips the next position if nothing happens there.
	 *
	 * @return true if the generator has been moved past the position, false if it is where it was and Minecraft has to go on
	 */
	public boolean skip(ChunkAccess chunk, LegacyRandomSource random) {
		long now = random.seed.get();
		if (next == count || states[next] != now) {
			drawAhead(chunk, now, Math.clamp(expectedDraws - draws, 1, MAX_DRAWS));
		}
		draws++;
		if (!isQuiet[next]) {
			clear();
			return false;
		}
		LegacyRandom.advance(random, now, states[++next]);
		return true;
	}

	private void drawAhead(ChunkAccess chunk, long from, int count) {
		int bottom = -chunk.getSectionIndex(0) << 4;
		state = from;
		for (int i = 0; i < count; i++) {
			states[i] = state;
			int x = nextInt(16);
			int z = nextInt(16);
			xs[i] = x;
			zs[i] = z;
			ys[i] = bottom + nextInt(chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) + 2 - bottom);
		}
		states[count] = state;
		prefetch(chunk, count);
		int west = chunk.getPos().getMinBlockX();
		int north = chunk.getPos().getMinBlockZ();
		for (int i = 0; i < count; i++) {
			pos.set(west + xs[i], ys[i], north + zs[i]);
			isQuiet[i] = ys[i] <= bottom || chunk.getBlockState(pos).isRedstoneConductor(chunk, pos);
		}
		this.count = count;
		next = 0;
	}

	/** Reads the memory of all positions step by step. No read of a step depends on another one, so the processor waits for all at once. */
	private void prefetch(ChunkAccess chunk, int count) {
		var sections = chunk.getSections();
		int zeroIndex = chunk.getSectionIndex(0);
		int sum = 0;
		for (int i = 0; i < count; i++) {
			int section = (ys[i] >> 4) + zeroIndex;
			// One above the highest block may be outside of the world
			containers[i] = sections[Math.min(section, sections.length - 1)].getStates();
		}
		for (int i = 0; i < count; i++) {
			storages[i] = containers[i].data.storage();
		}
		for (int i = 0; i < count; i++) {
			sum += storages[i].getBits();
		}
		for (int i = 0; i < count; i++) {
			sum += storages[i].get((ys[i] & 15) << 8 | zs[i] << 4 | xs[i]);
		}
		sink = sum;
	}

	/** {@link LegacyRandomSource#nextInt(int)} on {@link #state}. */
	private int nextInt(int bound) {
		if ((bound & bound - 1) == 0) {
			return (int) ((long) bound * nextBits() >> 31);
		}
		while (true) {
			int bits = nextBits();
			int result = bits % bound;
			if (bits - result + (bound - 1) >= 0) {
				return result;
			}
		}
	}

	private int nextBits() {
		state = LegacyRandom.nextState(state);
		return LegacyRandom.bits(state);
	}
}
