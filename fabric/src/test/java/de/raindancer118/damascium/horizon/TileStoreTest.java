package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;
import net.minecraft.core.Registry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.level.chunk.storage.SimpleRegionStorage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TileStoreTest {
	private static final long TILE = TileKey.of(2, -40, 7);

	private static Registry<Biome> biomes;

	private final Random random = new Random(5);
	@TempDir
	Path folder;

	@BeforeAll
	static void minecraft() {
		biomes = AllBiomes.load(false);
	}

	private TileStore store() {
		return new TileStore(folder, "test", Level.OVERWORLD, biomes, DataFixers.getDataFixer());
	}

	private TileStore store(LongSupplier room) {
		return new TileStore(folder, "test", Level.OVERWORLD, biomes, DataFixers.getDataFixer(), room);
	}

	private Columns tile() {
		return Cells.columns(random, TileKey.SIDE, 40);
	}

	@Test
	void whatIsStoredComesBack() {
		var tile = tile();
		try (var store = store()) {
			assertNull(store.read(TILE));
			store.write(TILE, tile);
			assertEquals(tile, store.read(TILE));
			assertTrue(store.isSafe());
		}
		try (var store = store()) {
			assertEquals(tile, store.read(TILE));
			assertNull(store.read(TileKey.of(2, -41, 7)));
		}
	}

	@Test
	void tilesFromBeforeTheyWerePackedComeBack() throws IOException {
		var tile = tile();
		var named = NamedTile.of(tile, biomes);
		var tag = new CompoundTag();
		tag.putInt("format", 2);
		tag.putByteArray("cells", named.cells());
		tag.put("looks", list(named.looks()));
		tag.put("covers", list(named.covers()));
		tag.put("biomes", list(named.biomes()));
		var place = new ChunkPos(TileKey.x(TILE), TileKey.z(TILE));
		try (var old = new SimpleRegionStorage(new RegionStorageInfo("test", Level.OVERWORLD, "horizon2"), folder.resolve("2"),
				DataFixers.getDataFixer(), false, DataFixTypes.CHUNK)) {
			old.write(place, tag).join();
			tag.putInt("format", 1);
			old.write(new ChunkPos(TileKey.x(TILE) + 1, TileKey.z(TILE)), tag).join();
		}
		try (var store = store()) {
			assertEquals(tile, store.read(TILE));
			assertNull(store.read(TileKey.of(2, TileKey.x(TILE) + 1, TileKey.z(TILE))));
		}
	}

	private static ListTag list(List<String> names) {
		var list = new ListTag();
		names.forEach(name -> list.add(StringTag.valueOf(name)));
		return list;
	}

	/** Then the files of the world have to be looked through once more. */
	@Test
	void tellsIfSomethingCouldNotBeStored() throws IOException {
		// In the way of the folder for level 2
		Files.createFile(folder.resolve("2"));
		try (var store = store()) {
			store.write(TILE, tile());
			assertFalse(store.isSafe());
			store.write(TileKey.of(1, 0, 0), tile());
			assertFalse(store.isSafe());
		}
	}

	/** The game needs the rest of the disk for the world itself. */
	@Test
	void leavesRoomForTheWorld() {
		var room = new AtomicLong(TileStore.ROOM);
		var tile = tile();
		long other = TileKey.of(2, -41, 7);
		try (var store = store(room::get)) {
			store.write(TILE, tile);
			assertTrue(store.isSafe());
			room.set(TileStore.ROOM - 1);
			store.write(other, tile());
			assertFalse(store.isSafe());
			assertNull(store.read(other));
			assertEquals(tile, store.read(TILE));
		}
	}

	/** Each would write over what the other one has just stored. */
	@Test
	void twoGamesDoNotShareFiles() {
		var tile = tile();
		try (var first = store(); var second = store()) {
			first.write(TILE, tile);
			assertNull(second.read(TILE));
			second.write(TILE, tile());
			assertFalse(second.isSafe());
			assertTrue(first.isSafe());
		}
		try (var store = store()) {
			assertEquals(tile, store.read(TILE));
		}
	}

	/** The names of dimensions come from the server. */
	@Test
	void staysInItsFolder() {
		assertEquals(folder.resolve("minecraft/the_end"), StoredWorld.folder(folder, ResourceLocation.withDefaultNamespace("the_end")));
		for (var name : new String[] {"a:../../../x", "..:x", "a:/etc", "a:b/../../../c", ".:."}) {
			var there = StoredWorld.folder(folder, ResourceLocation.parse(name));
			assertTrue(there.normalize().startsWith(folder) && !there.normalize().equals(folder), name + " leads to " + there);
		}
	}
}
