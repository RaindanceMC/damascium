package de.raindancer118.damascium.horizon;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.LongCollection;
import it.unimi.dsi.fastutil.longs.LongConsumer;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.function.UnaryOperator;
import net.minecraft.world.level.ChunkPos;

/**
 * The columns of all tiles. Chunks go into those of level 0, and every coarser one follows from the four below it. Keeps in memory what was
 * asked for last. Only for one thread.
 */
final class TileData {
	interface Storage extends AutoCloseable {
		/** @return null if there is none. Any thread may ask */
		Columns read(long tile);

		void write(long tile, Columns columns);

		/** @return what does the same later on. To prepare that is most of the work, which any thread may do */
		default Runnable prepare(long tile, Columns columns) {
			return () -> write(tile, columns);
		}

		/** @return whether everything that was ever written has arrived, waits for the last of it */
		default boolean isSafe() {
			return true;
		}

		/** Only returns when everything has arrived. */
		@Override
		default void close() {}
	}

	/** What a chunk looks like from far away. */
	record Scanned(ChunkPos pos, Columns columns) {}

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

	/** Of a tile of level 0, along each axis. */
	private static final int CHUNKS = TileKey.SIDE / ChunkScan.SIDE;

	/** So many are read at once before somebody looks how much that was. */
	private static final int STEP = 16;

	private final Storage storage;
	/** Hears of every tile that has changed. */
	private final LongConsumer listener;
	private final Helpers helpers;
	private final long mostBytes;
	/** Those that were used last are at the end. */
	private final Long2ObjectLinkedOpenHashMap<Entry> entries = new Long2ObjectLinkedOpenHashMap<>();
	/** By level, those that the coarser one above does not know yet. */
	private final LongLinkedOpenHashSet[] risen = new LongLinkedOpenHashSet[TileKey.HIGHEST_LEVEL];
	private long bytes;

	TileData(Storage storage, Helpers helpers, LongConsumer listener, long mostBytes) {
		this.storage = storage;
		this.helpers = helpers;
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
		return entry == null ? add(tile, storage.read(tile)) : entry;
	}

	private Entry add(long tile, Columns columns) {
		var entry = new Entry();
		entry.columns = columns;
		entries.put(tile, entry);
		bytes += entry.size();
		return entry;
	}

	boolean hasAll(LongCollection tiles) {
		return tiles.longStream().allMatch(entries::containsKey);
	}

	/** Reads all of these at the same time that are not in memory yet. */
	private void fetch(LongCollection tiles) {
		read(tiles.longStream().filter(tile -> !entries.containsKey(tile)).boxed().toList());
	}

	private void read(List<Long> missing) {
		var found = helpers.each(missing, storage::read);
		for (int i = 0; i < found.size(); i++) {
			add(missing.get(i), found.get(i));
		}
	}

	/**
	 * The same for tiles that somebody needs one after the other, in this order. Those at the end are left out if the first ones would have
	 * to go for them.
	 */
	void fetchFirst(LongCollection tiles) {
		long most = mostBytes / 2;
		long taken = 0;
		var missing = new ArrayList<Long>(STEP);
		for (long tile : tiles) {
			// What is about to be used is the last to go
			var known = entries.getAndMoveToLast(tile);
			if (known == null) {
				missing.add(tile);
			} else {
				taken += known.size();
			}
			if (missing.size() == STEP) {
				long before = bytes;
				read(missing);
				taken += bytes - before;
				missing.clear();
			}
			if (taken > most) {
				break;
			}
		}
		read(missing);
	}

	/** @return whether somebody has looked through this chunk */
	boolean isKnown(int chunkX, int chunkZ) {
		var columns = get(TileKey.at(0, chunkX * ChunkScan.SIDE, chunkZ * ChunkScan.SIDE));
		int x = Math.floorMod(chunkX * ChunkScan.SIDE, TileKey.SIDE);
		int z = Math.floorMod(chunkZ * ChunkScan.SIDE, TileKey.SIDE);
		return columns != null && columns.isKnown(z * TileKey.SIDE + x);
	}

	/** Takes in what chunks look like now. Coarser tiles only follow with {@link #settle}, since chunks rarely come alone. */
	void put(List<Scanned> chunks) {
		var tiles = new Long2ObjectLinkedOpenHashMap<Columns[]>();
		for (var chunk : chunks) {
			var pos = chunk.pos;
			long tile = TileKey.at(0, pos.getMinBlockX(), pos.getMinBlockZ());
			int place = Math.floorMod(pos.z, CHUNKS) * CHUNKS + Math.floorMod(pos.x, CHUNKS);
			tiles.computeIfAbsent(tile, any -> new Columns[CHUNKS * CHUNKS])[place] = chunk.columns;
		}
		change(tiles, UnaryOperator.identity());
		makeRoom();
	}

	private void set(Entry entry, Columns columns) {
		bytes -= entry.size();
		entry.columns = columns;
		entry.isNew = true;
		bytes += entry.size();
	}

	/** A tile, what it was before, and what is not the same any more. */
	private record Change(long tile, Entry entry, Columns[] parts) {
		/** @return what it is now, or null if that is the same */
		Columns after(UnaryOperator<Columns[]> finish) {
			var before = entry.columns == null ? Columns.unknown(TileKey.SIDE) : entry.columns;
			var after = before.with(finish.apply(parts));
			return after.equals(before) ? null : after;
		}
	}

	/** @param finish makes parts of the tile out of those that are given here. Several threads need it at once */
	private void change(Long2ObjectLinkedOpenHashMap<Columns[]> tiles, UnaryOperator<Columns[]> finish) {
		fetch(tiles.keySet());
		var changes = new ArrayList<Change>();
		for (var tile : tiles.long2ObjectEntrySet()) {
			changes.add(new Change(tile.getLongKey(), entry(tile.getLongKey()), tile.getValue()));
		}
		var after = helpers.each(changes, change -> change.after(finish));
		for (int i = 0; i < changes.size(); i++) {
			if (after.get(i) != null) {
				change(changes.get(i), after.get(i));
			}
		}
	}

	private void change(Change change, Columns after) {
		set(change.entry, after);
		int level = TileKey.level(change.tile);
		if (level < TileKey.HIGHEST_LEVEL) {
			risen[level].add(change.tile);
		}
		listener.accept(change.tile);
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
		for (int i = 0; i < risen.length; i++) {
			int level = i;
			var finer = risen[level];
			if (finer.isEmpty()) {
				continue;
			}
			fetch(finer);
			var coarser = new Long2ObjectLinkedOpenHashMap<Columns[]>();
			for (long tile : finer) {
				int place = (TileKey.z(tile) & 1) * 2 + (TileKey.x(tile) & 1);
				coarser.computeIfAbsent(TileKey.parent(tile), any -> new Columns[4])[place] = entry(tile).columns;
			}
			finer.clear();
			change(coarser, tiles -> Arrays.stream(tiles).map(tile -> tile == null ? null : new TileMerger().merge(tile, level))
					.toArray(Columns[]::new));
		}
	}

	/** Stores everything that is new. If the game ends in the middle of it, the next look at a chunk still finds what is missing. */
	void save() {
		settle();
		var tiles = new ArrayList<Long2ObjectMap.Entry<Entry>>();
		entries.long2ObjectEntrySet().stream().filter(tile -> tile.getValue().isNew).forEach(tiles::add);
		tiles.sort(Comparator.comparingInt(tile -> -TileKey.level(tile.getLongKey())));
		helpers.each(tiles, tile -> storage.prepare(tile.getLongKey(), tile.getValue().columns)).forEach(Runnable::run);
		tiles.forEach(tile -> tile.getValue().isNew = false);
	}

	/** Much at once. What is new only goes if that is not enough, because it has to be stored before and may soon change again. */
	private void makeRoom() {
		if (bytes > mostBytes) {
			long most = mostBytes / 4 * 3;
			forget(most);
			if (bytes > most) {
				shrink(most);
			}
		}
	}

	/** Afterwards, everything that is still in memory does not take more than so many bytes. */
	void shrink(long most) {
		save();
		forget(most);
	}

	/** Those that nobody has used for the longest time go first. */
	private void forget(long most) {
		var all = entries.values().iterator();
		while (bytes > most && entries.size() > 1 && all.hasNext()) {
			var entry = all.next();
			if (!entry.isNew) {
				bytes -= entry.size();
				all.remove();
			}
		}
	}
}
