package de.raindancer118.damascium.effects;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.ToIntFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * Knows the blocks around the player that something comes from: leaves with air below them, fires, flowers. Goes through the chunks that
 * the client has anyway, a few sections in every tick and those nearby more often. So a place may be gone already, and whoever uses one has
 * to look at it.
 */
final class Sites {
	/** What one section has, by kind. */
	private static final class Found {
		final long[][] places = new long[Site.COUNT][];
	}

	/** One section takes about 20 µs if there is anything in it. */
	private static final long MOST_NANOS = 150_000;
	/** In ticks, between looks at what is known already. */
	private static final int AGAIN = 3;
	/** After so many of these looks, chunks may have come that were not there before. */
	private static final int COMING = 7;

	/** Which kinds a block may belong to, as bits. */
	private final ToIntFunction<BlockState> kinds;
	private final Map<BlockState, Integer> known = new IdentityHashMap<>();
	private final Long2ObjectOpenHashMap<Found> sections = new Long2ObjectOpenHashMap<>();
	private final LongArrayList[] all = new LongArrayList[Site.COUNT];
	private final LongArrayList[] scratch = new LongArrayList[Site.COUNT];
	private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
	/** Sections around the player from near to far, as steps. */
	private int[] steps = {};
	private int reach = -1;
	private int next;
	/** Whether the chunk of any of them was not there yet. */
	private boolean isAnyMissing;
	private int sinceNear;
	private int sinceScan;
	private int sinceMissing;
	private long middle = Long.MIN_VALUE;
	private boolean isChanged;
	private int wanted;

	Sites(ToIntFunction<BlockState> kinds) {
		this.kinds = kinds;
		for (int i = 0; i < Site.COUNT; i++) {
			all[i] = new LongArrayList();
			scratch[i] = new LongArrayList();
		}
	}

	void clear() {
		sections.clear();
		known.clear();
		for (var places : all) {
			places.clear();
		}
		middle = Long.MIN_VALUE;
	}

	/** @return all known places of this kind, see {@link BlockPos#asLong} */
	LongArrayList of(Site site) {
		return all[site.ordinal()];
	}

	/**
	 * @param wanted kinds that somebody asks for now, as bits
	 * @param reach how far away a place may be, in blocks
	 */
	void tick(Level level, int x, int y, int z, int wanted, int reach) {
		if (wanted != this.wanted) {
			this.wanted = wanted;
			clear();
		}
		if (wanted == 0) {
			return;
		}
		int far = reach + 15 >> 4;
		if (far != this.reach) {
			this.reach = far;
			steps = steps(far);
			middle = Long.MIN_VALUE;
		}
		long here = SectionPos.asLong(x >> 4, y >> 4, z >> 4);
		if (here != middle) {
			middle = here;
			next = 0;
			forgetFar(x >> 4, y >> 4, z >> 4);
		}
		long start = System.nanoTime();
		boolean isNew;
		// Goes on as long as there is something nobody has seen yet. After that, looking at one section again is enough
		do {
			isNew = scanNext(level, x >> 4, y >> 4, z >> 4);
		} while (isNew && System.nanoTime() - start < MOST_NANOS);
		if (isChanged) {
			collect();
		}
	}

	/** @return whether to go on at once */
	private boolean scanNext(Level level, int x, int y, int z) {
		boolean isAgain = next >= steps.length;
		if (isAgain) {
			if (++sinceScan < AGAIN) {
				return false;
			}
			sinceScan = 0;
			if (isAnyMissing && ++sinceMissing >= COMING) {
				// Goes through all of them once more, those that are known take no time
				sinceMissing = 0;
				isAnyMissing = false;
				next = 0;
				return true;
			}
			// Those next to the player are looked at every other time
			int count = steps.length;
			int index = (sinceNear++ & 1) == 0 ? sinceNear / 2 % Math.min(27, count) : sinceNear / 2 % count;
			scan(level, x, y, z, steps[index]);
			return false;
		}
		int step = steps[next++];
		if (!sections.containsKey(SectionPos.asLong(x + stepX(step), y + stepY(step), z + stepZ(step)))) {
			scan(level, x, y, z, step);
		}
		return true;
	}

	private static int stepX(int step) {
		return (step & 0xFF) - 64;
	}

	private static int stepY(int step) {
		return (step >> 8 & 0xFF) - 64;
	}

	private static int stepZ(int step) {
		return (step >> 16 & 0xFF) - 64;
	}

	/** Not as far up and down, because there is less to see. */
	private static int[] steps(int reach) {
		int high = Math.min(reach, 2);
		var steps = new Integer[(2 * reach + 1) * (2 * reach + 1) * (2 * high + 1)];
		int count = 0;
		for (int x = -reach; x <= reach; x++) {
			for (int z = -reach; z <= reach; z++) {
				for (int y = -high; y <= high; y++) {
					steps[count++] = x + 64 | y + 64 << 8 | z + 64 << 16;
				}
			}
		}
		Arrays.sort(steps, Comparator.comparingInt(Sites::distance));
		return Arrays.stream(steps).mapToInt(Integer::intValue).toArray();
	}

	private static int distance(int step) {
		return stepX(step) * stepX(step) + stepY(step) * stepY(step) + stepZ(step) * stepZ(step);
	}

	private void forgetFar(int x, int y, int z) {
		var all = sections.long2ObjectEntrySet().fastIterator();
		while (all.hasNext()) {
			long section = all.next().getLongKey();
			if (Math.abs(SectionPos.x(section) - x) > reach || Math.abs(SectionPos.y(section) - y) > Math.min(reach, 2)
					|| Math.abs(SectionPos.z(section) - z) > reach) {
				all.remove();
				isChanged = true;
			}
		}
	}

	private void scan(Level level, int x, int y, int z, int step) {
		int sectionX = x + stepX(step);
		int sectionY = y + stepY(step);
		int sectionZ = z + stepZ(step);
		long key = SectionPos.asLong(sectionX, sectionY, sectionZ);
		int index = level.getSectionIndexFromSectionY(sectionY);
		if (index < 0 || index >= level.getSectionsCount()) {
			return;
		}
		var chunk = level.getChunkSource().getChunkNow(sectionX, sectionZ);
		if (chunk == null) {
			isAnyMissing = true;
			return;
		}
		var section = chunk.getSection(index);
		var before = sections.get(key);
		if (section.hasOnlyAir() || !section.maybeHas(state -> (kindsOf(state) & wanted) != 0)) {
			if (before == null) {
				sections.put(key, new Found());
			} else if (Arrays.stream(before.places).anyMatch(Objects::nonNull)) {
				sections.put(key, new Found());
				isChanged = true;
			}
			return;
		}
		search(level, section, sectionX << 4, sectionY << 4, sectionZ << 4);
		var found = before == null ? new Found() : before;
		for (int kind = 0; kind < Site.COUNT; kind++) {
			var places = scratch[kind];
			if (!isSame(places, found.places[kind])) {
				found.places[kind] = places.isEmpty() ? null : places.toLongArray();
				isChanged = true;
			}
		}
		sections.put(key, found);
	}

	private static boolean isSame(LongArrayList places, long[] before) {
		int count = before == null ? 0 : before.length;
		return places.size() == count && (count == 0 || Arrays.equals(places.elements(), 0, count, before, 0, count));
	}

	private int kindsOf(BlockState state) {
		var kinds = known.get(state);
		if (kinds == null) {
			kinds = this.kinds.applyAsInt(state);
			known.put(state, kinds);
		}
		return kinds;
	}

	private void search(Level level, LevelChunkSection section, int x, int y, int z) {
		for (var places : scratch) {
			places.clear();
		}
		BlockState last = null;
		int lastKinds = 0;
		for (int index = 0; index < 4096; index++) {
			var state = section.getBlockState(index & 15, index >> 8, index >> 4 & 15);
			if (state != last) {
				last = state;
				lastKinds = kindsOf(state) & wanted;
			}
			for (int kinds = lastKinds; kinds != 0; kinds &= kinds - 1) {
				int kind = Integer.numberOfTrailingZeros(kinds);
				pos.set(x + (index & 15), y + (index >> 8), z + (index >> 4 & 15));
				if (Site.ALL[kind].isGood(level, state, pos)) {
					scratch[kind].add(pos.asLong());
				}
			}
		}
	}

	private void collect() {
		isChanged = false;
		for (int kind = 0; kind < Site.COUNT; kind++) {
			all[kind].clear();
		}
		for (var found : sections.values()) {
			for (int kind = 0; kind < Site.COUNT; kind++) {
				var places = found.places[kind];
				if (places != null) {
					all[kind].addElements(all[kind].size(), places);
				}
			}
		}
	}

	/** For looking around while nobody plays. */
	int sectionCount() {
		return sections.size();
	}
}
