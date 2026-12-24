package de.raindancer118.damascium.horizon;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongConsumer;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;

/**
 * The columns of all tiles. Chunks go into those of level 0, and every coarser one follows from the four below it. Keeps in memory what was
 * asked for last. Only for one thread.
 */
final class TileData {
	interface Storage {
		/** @return null if there is none */
		Columns read(long tile);

		void write(long tile, Columns columns);
	}

	private static final class Entry {
		/** Null if nobody has seen any of it. */
		Columns columns;
		/** Whether the storage has something else. */
		boolean isNew;

		/** @return about how many bytes it takes */
		int size() {
			return columns == null ? 64 : 8 * columns.size() + 8 * columns.side * columns.side;
		}
	}

	private final Storage storage;
	/** Hears of every tile that has changed. */
	private final LongConsumer listener;
	private final long mostBytes;
	/** Those that were used last are at the end. */
	private final Long2ObjectLinkedOpenHashMap<Entry> entries = new Long2ObjectLinkedOpenHashMap<>();
	/** By level, those that the coarser one above does not know yet. */
	private final LongLinkedOpenHashSet[] risen = new LongLinkedOpenHashSet[TileKey.HIGHEST_LEVEL];
	private final TileMerger merger = new TileMerger();
	private long bytes;

	TileData(Storage storage, LongConsumer listener, long mostBytes) {
		this.storage = storage;
		this.listener = listener;
		this.mostBytes = mostBytes;
		for (int level = 0; level < risen.length; level++) {
			risen[level] = new LongLinkedOpenHashSet();
		}
	}

	/** @return null if nobody has seen any of it */
	Columns get(long tile) {
		var columns = entry(tile).columns;
		makeRoom();
		return columns;
	}

	private Entry entry(long tile) {
		var entry = entries.getAndMoveToLast(tile);
		if (entry == null) {
			entry = new Entry();
			entry.columns = storage.read(tile);
			entries.put(tile, entry);
			bytes += entry.size();
		}
		return entry;
	}

	/** @return whether somebody has looked through this chunk */
	boolean isKnown(int chunkX, int chunkZ) {
		var columns = get(TileKey.at(0, chunkX * ChunkScan.SIDE, chunkZ * ChunkScan.SIDE));
		int x = Math.floorMod(chunkX * ChunkScan.SIDE, TileKey.SIDE);
		int z = Math.floorMod(chunkZ * ChunkScan.SIDE, TileKey.SIDE);
		return columns != null && columns.isKnown(z * TileKey.SIDE + x);
	}

	/** Takes in what a chunk looks like now. Coarser tiles only follow with {@link #settle}, since chunks rarely come alone. */
	void put(int chunkX, int chunkZ, Columns chunk) {
		long tile = TileKey.at(0, chunkX * ChunkScan.SIDE, chunkZ * ChunkScan.SIDE);
		int x = Math.floorMod(chunkX * ChunkScan.SIDE, TileKey.SIDE);
		int z = Math.floorMod(chunkZ * ChunkScan.SIDE, TileKey.SIDE);
		change(tile, x, z, chunk);
		makeRoom();
	}

	private void set(Entry entry, Columns columns) {
		bytes -= entry.size();
		entry.columns = columns;
		entry.isNew = true;
		bytes += entry.size();
	}

	private void change(long tile, int x, int z, Columns part) {
		var entry = entry(tile);
		var before = entry.columns == null ? Columns.unknown(TileKey.SIDE) : entry.columns;
		var after = before.with(x, z, part);
		if (after.equals(before)) {
			return;
		}
		set(entry, after);
		if (TileKey.level(tile) < TileKey.HIGHEST_LEVEL) {
			risen[TileKey.level(tile)].add(tile);
		}
		listener.accept(tile);
	}

	/** Takes a whole tile from somebody who has all levels. */
	void replace(long tile, Columns columns) {
		var entry = entry(tile);
		set(entry, columns);
		listener.accept(tile);
		makeRoom();
	}

	/** Afterwards all levels agree. */
	void settle() {
		int half = TileKey.SIDE / 2;
		for (var level : risen) {
			while (!level.isEmpty()) {
				long tile = level.removeFirstLong();
				var columns = entry(tile).columns;
				change(TileKey.parent(tile), (TileKey.x(tile) & 1) * half, (TileKey.z(tile) & 1) * half, merger.merge(columns));
			}
		}
	}

	/** Stores everything that is new. If the game ends in the middle of it, the next look at a chunk still finds what is missing. */
	void save() {
		settle();
		for (int level = TileKey.HIGHEST_LEVEL; level >= 0; level--) {
			for (var entry : entries.long2ObjectEntrySet()) {
				if (entry.getValue().isNew && TileKey.level(entry.getLongKey()) == level) {
					storage.write(entry.getLongKey(), entry.getValue().columns);
					entry.getValue().isNew = false;
				}
			}
		}
	}

	private void makeRoom() {
		if (bytes <= mostBytes) {
			return;
		}
		save();
		while (bytes > mostBytes && entries.size() > 1) {
			bytes -= entries.removeFirst().size();
		}
	}
}
