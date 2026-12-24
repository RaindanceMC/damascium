package de.raindancer118.damascium.world;

import java.util.Iterator;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.util.BitStorage;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Iterates over the chunks of a tick like Minecraft does, but brings the data of the next ones into the processor's cache before it is
 * their
 * turn. The order is random, so nothing about the next chunk is cached otherwise. Lemma "reading ahead" of docs/proof/world.md.
 *
 * <p>Each step reads the memory of all chunks in a group before the next step begins. None of these reads depends on another one, so the
 * processor waits for all of them at the same time.
 */
public final class ChunkPrefetch<T> implements Iterator<T> {
	/** More chunks at once would push the first ones out of the cache again. */
	private static final int GROUP_SIZE = 16;
	/** Sections with randomly ticking blocks in a whole group. Few chunks have more than eight of them. */
	private static final int MAX_SECTIONS = GROUP_SIZE * 8;
	private static final int LONGS_PER_CACHE_LINE = 8;
	private static final long[] NO_HEIGHTS = {};

	private final List<T> list;
	private final Iterator<T> iterator;
	private final Function<T, ChunkAccess> toChunk;
	private final Predicate<ChunkAccess> mayLive;
	private final Consumer<ChunkAccess> beforeTurn;

	private final ChunkAccess[] group = new ChunkAccess[GROUP_SIZE];
	private final long[][] heights = new long[GROUP_SIZE][];
	private final LevelChunkSection[] tickingSections = new LevelChunkSection[MAX_SECTIONS];
	private final PalettedContainer.Data<?>[] datas = new PalettedContainer.Data[MAX_SECTIONS];
	private final BitStorage[] storages = new BitStorage[MAX_SECTIONS];
	private final Palette<?>[] palettes = new Palette[MAX_SECTIONS];
	/** Index of the next chunk in the list. */
	private int next;
	/** One bit for each chunk of the current group that may live. */
	private int livingBits;
	/** Receives everything that was only read for the cache, so that the JIT cannot remove the reads. */
	long sink;

	/**
	 * @param list what the iterator goes through
	 * @param mayLive a guess whether Minecraft does anything with this chunk. All others are not prefetched
	 * @param beforeTurn is called with each chunk that may live right before the iterator returns it
	 */
	public ChunkPrefetch(List<T> list, Iterator<T> iterator, Function<T, ChunkAccess> toChunk, Predicate<ChunkAccess> mayLive,
			Consumer<ChunkAccess> beforeTurn) {
		this.list = list;
		this.iterator = iterator;
		this.toChunk = toChunk;
		this.mayLive = mayLive;
		this.beforeTurn = beforeTurn;
	}

	@Override
	public boolean hasNext() {
		return iterator.hasNext();
	}

	@Override
	public T next() {
		if (next % GROUP_SIZE == 0) {
			prefetchGroup();
		}
		var element = iterator.next();
		if ((livingBits >> next++ % GROUP_SIZE & 1) != 0) {
			beforeTurn.accept(toChunk.apply(element));
		}
		return element;
	}

	private void prefetchGroup() {
		int chunkCount = collectGroup();
		prefetchHeights(chunkCount);
		prefetchBlocks(collectTickingSections(chunkCount));
	}

	private int collectGroup() {
		int count = 0;
		livingBits = 0;
		int end = Math.min(next + GROUP_SIZE, list.size());
		for (int i = next; i < end; i++) {
			var chunk = toChunk.apply(list.get(i));
			if (mayLive.test(chunk)) {
				group[count++] = chunk;
				livingBits |= 1 << i - next;
			}
		}
		return count;
	}

	private void prefetchHeights(int chunkCount) {
		for (int i = 0; i < chunkCount; i++) {
			// Asking for a heightmap that is not there would compute it
			heights[i] = group[i].hasPrimedHeightmap(Heightmap.Types.WORLD_SURFACE)
					? group[i].getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE).getRawData()
					: NO_HEIGHTS;
		}
		long sum = 0;
		for (int i = 0; i < chunkCount; i++) {
			for (int k = 0; k < heights[i].length; k += LONGS_PER_CACHE_LINE) {
				sum += heights[i][k];
			}
		}
		sink += sum;
	}

	private int collectTickingSections(int chunkCount) {
		int count = 0;
		for (int i = 0; i < chunkCount; i++) {
			var sections = group[i].getSections();
			var known = (Object) group[i] instanceof RandomTickSections.Chunk chunk ? chunk.damascium$randomTickSections() : null;
			if (known != null) {
				for (long bits = known.bits(); bits != 0 && count < MAX_SECTIONS; bits &= bits - 1) {
					tickingSections[count++] = sections[Long.numberOfTrailingZeros(bits)];
				}
				continue;
			}
			for (var section : sections) {
				if (section.isRandomlyTicking() && count < MAX_SECTIONS) {
					tickingSections[count++] = section;
				}
			}
		}
		return count;
	}

	private void prefetchBlocks(int sectionCount) {
		for (int i = 0; i < sectionCount; i++) {
			datas[i] = tickingSections[i].getStates().data;
		}
		for (int i = 0; i < sectionCount; i++) {
			storages[i] = datas[i].storage();
			palettes[i] = datas[i].palette();
		}
		long sum = 0;
		for (int i = 0; i < sectionCount; i++) {
			sum += storages[i].getRaw().length + palettes[i].getSize();
		}
		sink += sum;
	}
}
