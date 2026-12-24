package de.raindancer118.damascium.world;

import de.raindancer118.damascium.ForeignMixins;
import java.io.Serializable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.BitStorage;
import net.minecraft.util.RandomSource;
import net.minecraft.util.ThreadingDetector;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;

/**
 * The next places in a chunk where Minecraft would look whether mobs may appear. Their blocks lie all over the memory, and nearly all
 * of them are stone. See docs/proof/world.md, theorem 12.
 */
public final class SpawnDraws {
	/** Minecraft has seven kinds of mobs that appear on their own. */
	private static final int MOST = 8;
	private static final long FACTOR = 25214903917L;
	private static final long MASK = (1L << 48) - 1;

	/** The state of the generator before each place, and after the last one. */
	private final long[] states = new long[MOST + 1];
	private final int[] xs = new int[MOST];
	private final int[] ys = new int[MOST];
	private final int[] zs = new int[MOST];
	private final boolean[] quiet = new boolean[MOST];
	@SuppressWarnings("unchecked")
	private final PalettedContainer<BlockState>[] containers = new PalettedContainer[MOST];
	private final BitStorage[] storages = new BitStorage[MOST];
	private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
	/** How many are known and how many of them have been used. */
	private int count, next;
	/** How often Minecraft has asked for this chunk, and for the last one. */
	private int asked, usual = MOST;
	private long state;
	/** Keeps the compiler from leaving out what only warms up the cache. */
	int warmth;

	public interface Holder {
		SpawnDraws damascium$draws();
	}

	private interface Spawning extends Serializable {
		void spawn(MobCategory kind, ServerLevel level, LevelChunk chunk, NaturalSpawner.SpawnPredicate mayAppear,
				NaturalSpawner.AfterSpawnCallback appeared);
	}

	/** Whether nobody else has a say in how Minecraft draws a place and what it asks there. */
	private static final class Theirs {
		static final boolean MINECRAFTS = !ForeignMixins.isChanged(NaturalSpawner.class,
				ForeignMixins.name((Spawning) NaturalSpawner::spawnCategoryForChunk));
	}

	/** Like {@link #skip(ChunkAccess, LegacyRandomSource)}, for any generator */
	public static boolean isQuiet(SpawnDraws draws, LevelChunk chunk, RandomSource random) {
		return Theirs.MINECRAFTS && random.getClass() == LegacyRandomSource.class && draws.skip(chunk, (LegacyRandomSource) random);
	}

	/** Before the first place of a chunk. */
	public void begin() {
		if (asked > 0) {
			usual = asked;
		}
		asked = 0;
		forget();
	}

	private void forget() {
		count = 0;
		next = 0;
	}

	/**
	 * @return true if nothing happens at the next place. The generator has passed it then. Otherwise it is where it was, and Minecraft has
	 * to go on.
	 */
	public boolean skip(ChunkAccess chunk, LegacyRandomSource random) {
		long now = random.seed.get();
		if (next == count || states[next] != now) {
			look(chunk, now, Math.clamp(usual - asked, 1, MOST));
		}
		asked++;
		if (!quiet[next]) {
			forget();
			return false;
		}
		if (!random.seed.compareAndSet(now, states[++next])) {
			throw ThreadingDetector.makeThreadingException("LegacyRandomSource", null);
		}
		return true;
	}

	private void look(ChunkAccess chunk, long from, int count) {
		int bottom = -chunk.getSectionIndex(0) << 4;
		state = from;
		for (int i = 0; i < count; i++) {
			states[i] = state;
			int x = xs[i] = draw(16);
			int z = zs[i] = draw(16);
			ys[i] = bottom + draw(chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) + 2 - bottom);
		}
		states[count] = state;
		warm(chunk, count);
		int west = chunk.getPos().getMinBlockX();
		int north = chunk.getPos().getMinBlockZ();
		for (int i = 0; i < count; i++) {
			pos.set(west + xs[i], ys[i], north + zs[i]);
			quiet[i] = ys[i] <= bottom || chunk.getBlockState(pos).isRedstoneConductor(chunk, pos);
		}
		this.count = count;
		next = 0;
	}

	/** Every loop asks the memory for things that do not depend on each other, so it can fetch them at the same time. */
	private void warm(ChunkAccess chunk, int count) {
		var sections = chunk.getSections();
		int above = chunk.getSectionIndex(0);
		int sum = 0;
		for (int i = 0; i < count; i++) {
			int section = (ys[i] >> 4) + above;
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
		warmth = sum;
	}

	/** {@link LegacyRandomSource#nextInt(int)} without the generator. */
	private int draw(int bound) {
		if ((bound & bound - 1) == 0) {
			return (int) ((long) bound * draw() >> 31);
		}
		while (true) {
			int any = draw();
			int result = any % bound;
			if (any - result + (bound - 1) >= 0) {
				return result;
			}
		}
	}

	private int draw() {
		state = state * FACTOR + 11 & MASK;
		return (int) (state >> 17);
	}
}
