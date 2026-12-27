package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.Bare;
import de.raindancer118.damascium.Given;
import de.raindancer118.damascium.sharing.Containers;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.level.chunk.storage.SectionStorage;
import net.minecraft.world.level.chunk.storage.SimpleRegionStorage;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Beds and work places are found where they are, before saving and after loading. */
class VillagesTest {
	@BeforeAll
	static void minecraft() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	/** Nothing but its height. */
	private static ServerLevel level() throws ReflectiveOperationException {
		var level = Bare.make(ServerLevel.class);
		Bare.put(level, Level.class, "dimensionTypeRegistration",
				Given.registries().lookupOrThrow(Registries.DIMENSION_TYPE).getOrThrow(BuiltinDimensionTypes.OVERWORLD));
		return level;
	}

	private static List<BlockPos> found(PoiManager manager, ChunkPos chunk) {
		return manager.getInChunk(type -> true, chunk, PoiManager.Occupancy.ANY).map(PoiRecord::getPos)
				.sorted(Comparator.comparingLong(BlockPos::asLong)).toList();
	}

	private static List<BlockPos> expected(Iterable<BlockPos> all, ChunkPos chunk) {
		var here = new ArrayList<BlockPos>();
		all.forEach(pos -> {
			if (ChunkPos.containing(pos).equals(chunk)) {
				here.add(pos);
			}
		});
		here.sort(Comparator.comparingLong(BlockPos::asLong));
		return here;
	}

	@Test
	void everythingIsFoundWhereItIs(@TempDir Path folder) throws Exception {
		var random = new Random(3);
		var level = level();
		var info = new RegionStorageInfo("test", Level.OVERWORLD, "poi");
		var types = BuiltInRegistries.POINT_OF_INTEREST_TYPE.listElements().toList();
		var registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
		var places = new HashSet<BlockPos>();
		var chunks = new ArrayList<ChunkPos>();
		for (int i = 0; i < 25; i++) {
			chunks.add(new ChunkPos(i % 5 - 2, i / 5 - 2));
		}
		try (var manager = Containers.places(info, folder, registries, level)) {
			chunks.forEach(chunk -> assertEquals(List.of(), found(manager, chunk)));
			for (int i = 0; i < 60; i++) {
				var pos = new BlockPos(random.nextInt(64) - 32, level.getMinY() + random.nextInt(level.getHeight()),
						random.nextInt(64) - 32);
				if (places.add(pos)) {
					manager.add(pos, types.get(random.nextInt(types.size())));
				}
				var chunk = ChunkPos.containing(pos);
				assertEquals(expected(places, chunk), found(manager, chunk));
			}
			var gone = places.iterator().next();
			manager.remove(gone);
			places.remove(gone);
			chunks.forEach(chunk -> assertEquals(expected(places, chunk), found(manager, chunk)));
			manager.flushAll();
			// Closing alone drops what waits to be written
			var storage = SectionStorage.class.getDeclaredField("simpleRegionStorage");
			storage.setAccessible(true);
			((SimpleRegionStorage) storage.get(manager)).synchronize(true).join();
		}
		int count = 0;
		try (var manager = Containers.places(info, folder, registries, level)) {
			for (var chunk : chunks) {
				var found = found(manager, chunk);
				assertEquals(expected(places, chunk), found);
				count += found.size();
			}
		}
		assertTrue(count > 40);
	}
}
