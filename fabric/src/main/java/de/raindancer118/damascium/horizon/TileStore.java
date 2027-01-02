package de.raindancer118.damascium.horizon;

import com.mojang.datafixers.DataFixer;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;
import net.minecraft.core.Registry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.DirectoryLock;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.level.chunk.storage.SimpleRegionStorage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Tiles on the disk, in the same files that Minecraft has for its chunks: one folder for each level, and 32 x 32 tiles in a file. */
final class TileStore implements TileData.Storage {
	private static final Logger LOG = LoggerFactory.getLogger("Damascium");
	private static final int FORMAT = 3;
	/** Without {@link Packed}. Any others are not read. */
	private static final int PLAIN_FORMAT = 2;
	/** So many bytes stay free, because without any the game could not store the world itself. */
	static final long ROOM = 1L << 30;
	/** Nobody ever converts tiles. But Paper refuses whatever is called a chunk and does not say where it belongs. */
	static final DataFixTypes KIND = DataFixTypes.POI_CHUNK;
	/** Tiles in a file. */
	private static final int TILES = 1024;

	/** By file, the tiles that are there, or will be as soon as somebody has time to write them. */
	private final Map<Path, BitSet> files = new ConcurrentHashMap<>();
	private final SimpleRegionStorage[] levels = new SimpleRegionStorage[TileKey.HIGHEST_LEVEL + 1];
	private final Path folder;
	private final String name;
	private final ResourceKey<Level> dimension;
	private final Registry<Biome> biomes;
	private final DataFixer fixer;
	/** How many bytes are free. */
	private final LongSupplier room;
	/** Null until somebody needs a file. */
	private DirectoryLock lock;
	/** Another game has the same files. Without them, everything only stays in memory for a while. */
	private boolean isTaken;
	/** Set by the threads that write. */
	private volatile boolean hasFailed;

	TileStore(Path folder, String name, ResourceKey<Level> dimension, Registry<Biome> biomes, DataFixer fixer) {
		this(folder, name, dimension, biomes, fixer, new FreeSpace(folder));
	}

	TileStore(Path folder, String name, ResourceKey<Level> dimension, Registry<Biome> biomes, DataFixer fixer, LongSupplier room) {
		this.fixer = fixer;
		this.room = room;
		this.folder = folder;
		this.name = name;
		this.dimension = dimension;
		this.biomes = biomes;
	}

	private Path folder(int level) {
		return folder.resolve(Integer.toString(level));
	}

	private Path file(long tile) {
		var place = place(tile);
		return folder(TileKey.level(tile)).resolve("r." + place.getRegionX() + "." + place.getRegionZ() + ".mca");
	}

	private synchronized SimpleRegionStorage level(int level) {
		if (levels[level] == null) {
			levels[level] = new SimpleRegionStorage(new RegionStorageInfo(name, dimension, "horizon" + level), folder(level), fixer, false,
					KIND);
		}
		return levels[level];
	}

	private static ChunkPos place(long tile) {
		return new ChunkPos(TileKey.x(tile), TileKey.z(tile));
	}

	/** Two games may play on the same server, and each would write over what the other one has just stored. */
	private synchronized boolean isOurs() {
		if (lock == null && !isTaken) {
			try {
				lock = DirectoryLock.create(folder);
			} catch (IOException | OverlappingFileLockException failure) {
				isTaken = true;
				hasFailed = true;
				LOG.warn("Far terrain is not stored this time, the files are not free", failure);
			}
		}
		return lock != null;
	}

	/** Otherwise Minecraft would make an empty file, and whoever asks would have to wait until it has written everything else. */
	private boolean isThere(long tile) {
		var tiles = files.computeIfAbsent(file(tile), TileStore::tilesIn);
		synchronized (tiles) {
			return tiles.get(placeInFile(tile));
		}
	}

	private static int placeInFile(long tile) {
		var place = place(tile);
		return place.getRegionLocalZ() * RegionReader.SIDE + place.getRegionLocalX();
	}

	/** A file begins with the places of everything that is in it. */
	private static BitSet tilesIn(Path file) {
		var tiles = new BitSet(TILES);
		if (!Files.exists(file)) {
			return tiles;
		}
		try (var from = new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
			for (int i = 0; i < TILES; i++) {
				tiles.set(i, from.readInt() != 0);
			}
		} catch (EOFException empty) {
			// Nobody has written anything yet
		} catch (IOException damaged) {
			// Whoever reads a tile will find out more
			tiles.set(0, TILES);
		}
		return tiles;
	}

	@Override
	public Columns read(long tile) {
		if (!isOurs() || !isThere(tile)) {
			return null;
		}
		try {
			var found = level(TileKey.level(tile)).read(place(tile)).join();
			return found.map(this::columns).orElse(null);
		} catch (RuntimeException damaged) {
			LOG.warn("Far terrain at {} cannot be read and comes back with the next visit", place(tile), damaged);
			return null;
		}
	}

	/** @return null if this has another format */
	private Columns columns(CompoundTag tag) {
		int format = tag.getInt("format");
		if (format != FORMAT && format != PLAIN_FORMAT) {
			return null;
		}
		var cells = tag.getByteArray("cells");
		return new NamedTile(format == PLAIN_FORMAT ? cells : Packed.open(cells, tag.getInt("size")), names(tag, "looks"),
				names(tag, "covers"), names(tag, "biomes")).columns(biomes);
	}

	private static List<String> names(CompoundTag tag, String list) {
		return tag.getList(list, Tag.TAG_STRING).stream().map(Tag::getAsString).toList();
	}

	@Override
	public void write(long tile, Columns columns) {
		prepare(tile, columns).run();
	}

	@Override
	public Runnable prepare(long tile, Columns columns) {
		var named = NamedTile.of(columns, biomes);
		var tag = new CompoundTag();
		tag.putInt("format", FORMAT);
		tag.putInt("size", named.cells().length);
		tag.putByteArray("cells", Packed.pack(named.cells()));
		tag.put("looks", list(named.looks()));
		tag.put("covers", list(named.covers()));
		tag.put("biomes", list(named.biomes()));
		return () -> write(tile, tag);
	}

	private void write(long tile, CompoundTag tag) {
		if (!isOurs() || !hasRoom()) {
			return;
		}
		var tiles = files.computeIfAbsent(file(tile), TileStore::tilesIn);
		synchronized (tiles) {
			tiles.set(placeInFile(tile));
		}
		level(TileKey.level(tile)).write(place(tile), tag).exceptionally(failure -> {
			// Most likely the next thousand tiles fail as well
			if (!hasFailed) {
				LOG.error("Far terrain at {} cannot be stored", place(tile), failure);
			}
			hasFailed = true;
			return null;
		});
	}

	private boolean hasRoom() {
		boolean hasRoom = room.getAsLong() >= ROOM;
		if (!hasRoom && !hasFailed) {
			LOG.warn("Far terrain is not stored any more, the disk is almost full");
			hasFailed = true;
		}
		return hasRoom;
	}

	private static ListTag list(List<String> names) {
		var list = new ListTag();
		names.forEach(name -> list.add(StringTag.valueOf(name)));
		return list;
	}

	@Override
	public boolean isSafe() {
		for (var level : levels) {
			if (level != null) {
				// May get here before the listener of write
				level.synchronize(false).exceptionally(failure -> {
					hasFailed = true;
					return null;
				}).join();
			}
		}
		return !hasFailed;
	}

	@Override
	public void close() {
		for (var level : levels) {
			if (level != null) {
				try {
					level.close();
				} catch (IOException failure) {
					LOG.error("Far terrain is not stored completely", failure);
				}
			}
		}
		if (lock != null) {
			try {
				lock.close();
			} catch (IOException failure) {
				LOG.warn("The files of far terrain stay locked", failure);
			}
		}
	}
}
