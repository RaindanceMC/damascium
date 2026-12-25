package de.raindancer118.damascium.horizon;

import com.mojang.datafixers.DataFixer;
import java.io.IOException;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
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
	/** Others are not read. */
	static final int FORMAT = 2;

	/** Files that are there, or will be as soon as somebody has time to write them. */
	private final Set<Path> files = new HashSet<>();
	private final SimpleRegionStorage[] levels = new SimpleRegionStorage[TileKey.HIGHEST_LEVEL + 1];
	private final Path folder;
	private final String name;
	private final ResourceKey<Level> dimension;
	private final Registry<Biome> biomes;
	private final DataFixer fixer;
	/** Null until somebody needs a file. */
	private DirectoryLock lock;
	/** Another game has the same files. Without them, everything only stays in memory for a while. */
	private boolean isTaken;
	/** Set by the threads that write. */
	private volatile boolean hasFailed;

	TileStore(Path folder, String name, ResourceKey<Level> dimension, Registry<Biome> biomes, DataFixer fixer) {
		this.fixer = fixer;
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

	private SimpleRegionStorage level(int level) {
		if (levels[level] == null) {
			levels[level] = new SimpleRegionStorage(new RegionStorageInfo(name, dimension, "horizon" + level), folder(level), fixer, false,
					DataFixTypes.CHUNK);
		}
		return levels[level];
	}

	private static ChunkPos place(long tile) {
		return new ChunkPos(TileKey.x(tile), TileKey.z(tile));
	}

	/** Two games may play on the same server, and each would write over what the other one has just stored. */
	private boolean isOurs() {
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

	@Override
	public Columns read(long tile) {
		if (!isOurs()) {
			return null;
		}
		var file = file(tile);
		if (!files.contains(file)) {
			if (!Files.exists(file)) {
				// Minecraft would make an empty one
				return null;
			}
			files.add(file);
		}
		try {
			var found = level(TileKey.level(tile)).read(place(tile)).join();
			return found.filter(tag -> tag.getInt("format") == FORMAT).map(this::columns).orElse(null);
		} catch (RuntimeException damaged) {
			LOG.warn("Far terrain at {} cannot be read and comes back with the next visit", place(tile), damaged);
			return null;
		}
	}

	private Columns columns(CompoundTag tag) {
		return new NamedTile(tag.getByteArray("cells"), names(tag, "looks"), names(tag, "covers"), names(tag, "biomes")).columns(biomes);
	}

	private static List<String> names(CompoundTag tag, String list) {
		return tag.getList(list, Tag.TAG_STRING).stream().map(Tag::getAsString).toList();
	}

	@Override
	public void write(long tile, Columns columns) {
		if (!isOurs()) {
			return;
		}
		var named = NamedTile.of(columns, biomes);
		var tag = new CompoundTag();
		tag.putInt("format", FORMAT);
		tag.putByteArray("cells", named.cells());
		tag.put("looks", list(named.looks()));
		tag.put("covers", list(named.covers()));
		tag.put("biomes", list(named.biomes()));
		files.add(file(tile));
		level(TileKey.level(tile)).write(place(tile), tag).exceptionally(failure -> {
			hasFailed = true;
			LOG.error("Far terrain at {} cannot be stored", place(tile), failure);
			return null;
		});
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
