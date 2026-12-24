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
 * Goes through the chunks of a tick like Minecraft does, but reads what the next ones consist of before it is their turn. See
 * docs/proof/world.md, reading ahead.
 */
public final class ChunkPrefetch<T> implements Iterator<T> {
	/** More would push the first ones out of the cache again. */
	private static final int GROUP = 16;
	/** How many sections with blocks that tick, of a whole group. Few chunks have more than eight. */
	private static final int MOST = GROUP * 8;
	/** How many numbers fit into a line of the cache. */
	private static final int LINE = 8;

	private final List<T> list;
	private final Iterator<T> chunks;
	private final Function<T, ChunkAccess> chunk;
	private final Predicate<ChunkAccess> ticks;
	private final Consumer<ChunkAccess> turn;
	private final ChunkAccess[] group = new ChunkAccess[GROUP];
	private final LevelChunkSection[][] sections = new LevelChunkSection[GROUP][];
	private final long[][] heights = new long[GROUP][];
	private final LevelChunkSection[] ticking = new LevelChunkSection[MOST];
	private final PalettedContainer.Data<?>[] datas = new PalettedContainer.Data[MOST];
	private final BitStorage[] storages = new BitStorage[MOST];
	private final Palette<?>[] palettes = new Palette[MOST];
	private int next;
	/** A bit for each of the group with which Minecraft does something. */
	private int busy;
	/** Keeps the compiler from leaving out what only warms up the cache. */
	long warmth;

	/**
	 * @param ticks a guess whether Minecraft does anything with this chunk
	 * @param turn hears of each of those right before it is its turn
	 */
	public ChunkPrefetch(List<T> list, Iterator<T> chunks, Function<T, ChunkAccess> chunk, Predicate<ChunkAccess> ticks,
			Consumer<ChunkAccess> turn) {
		this.list = list;
		this.chunks = chunks;
		this.chunk = chunk;
		this.ticks = ticks;
		this.turn = turn;
	}

	@Override
	public boolean hasNext() {
		return chunks.hasNext();
	}

	@Override
	public T next() {
		if (next % GROUP == 0) {
			warm();
		}
		var now = chunks.next();
		if ((busy >> next++ % GROUP & 1) != 0) {
			turn.accept(chunk.apply(now));
		}
		return now;
	}

	/** Every loop asks the memory for things that do not depend on each other, so it can fetch them at the same time. */
	private void warm() {
		int count = 0;
		busy = 0;
		for (int i = next; i < Math.min(next + GROUP, list.size()); i++) {
			var here = chunk.apply(list.get(i));
			if (ticks.test(here)) {
				group[count++] = here;
				busy |= 1 << i - next;
			}
		}
		for (int i = 0; i < count; i++) {
			sections[i] = group[i].getSections();
			heights[i] = group[i].hasPrimedHeightmap(Heightmap.Types.WORLD_SURFACE)
					? group[i].getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE).getRawData()
					: new long[0];
		}
		long sum = 0;
		for (int i = 0; i < count; i++) {
			for (int k = 0; k < heights[i].length; k += LINE) {
				sum += heights[i][k];
			}
		}
		int found = 0;
		for (int i = 0; i < count; i++) {
			var restless = (Object) group[i] instanceof RandomTickSections.Chunk known ? known.damascium$restless() : null;
			if (restless != null) {
				for (long left = restless.bits(); left != 0 && found < MOST; left &= left - 1) {
					ticking[found++] = sections[i][Long.numberOfTrailingZeros(left)];
				}
				continue;
			}
			for (var section : sections[i]) {
				if (section.isRandomlyTicking() && found < MOST) {
					ticking[found++] = section;
				}
			}
		}
		for (int i = 0; i < found; i++) {
			datas[i] = ticking[i].getStates().data;
		}
		for (int i = 0; i < found; i++) {
			storages[i] = datas[i].storage();
			palettes[i] = datas[i].palette();
		}
		for (int i = 0; i < found; i++) {
			sum += storages[i].getRaw().length + palettes[i].getSize();
		}
		warmth += sum;
	}
}
