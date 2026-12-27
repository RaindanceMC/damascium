package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.interfaces.block.IDhApiBiomeWrapper;
import com.seibel.distanthorizons.api.interfaces.block.IDhApiBlockStateWrapper;
import com.seibel.distanthorizons.api.interfaces.data.IDhApiTerrainDataCache;
import com.seibel.distanthorizons.api.interfaces.data.IDhApiTerrainDataRepo;
import com.seibel.distanthorizons.api.objects.DhApiResult;
import com.seibel.distanthorizons.api.objects.data.DhApiTerrainDataPoint;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.Registry;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Asks somebody who refuses whatever Distant Horizons refuses. */
class TakeoverTest {
	private static final int SIDE = ChunkScan.SIDE;
	/** So many chunks in each direction have been stored. */
	private static final int STORED = 6;
	private static final ChunkPos PLAYER = new ChunkPos(0, 0);

	private static Registry<Biome> biomes;

	private final Set<IDhApiTerrainDataCache> caches = new HashSet<>();
	private int refused;

	@BeforeAll
	static void load() {
		biomes = AllBiomes.load(false);
	}

	@BeforeEach
	void takeTheirPlace() {
		var stone = Blocks.STONE.defaultBlockState();
		var point = DhApiTerrainDataPoint.create((byte) 0, 0, 0, 0, 16, BorrowedChunkTest.wrap(IDhApiBlockStateWrapper.class, stone, false),
				BorrowedChunkTest.wrap(IDhApiBiomeWrapper.class, biomes.wrapAsHolder(biomes.byId(1)), false));
		var columns = new DhApiTerrainDataPoint[SIDE][SIDE][];
		for (var row : columns) {
			Arrays.fill(row, new DhApiTerrainDataPoint[] {point});
		}
		DhApi.Delayed.terrainRepo = BorrowedChunkTest.answer(IDhApiTerrainDataRepo.class, (method, arguments) -> switch (method) {
			case "createSoftCache" -> new IDhApiTerrainDataCache() {
				@Override
				public void clear() {}

				@Override
				public void close() {}
			};
			case "getAllTerrainDataAtChunkPos" -> {
				if (arguments[3] == null) {
					refused++;
					yield DhApiResult.createFail("Missing cache");
				}
				caches.add((IDhApiTerrainDataCache) arguments[3]);
				boolean isStored = Math.abs((int) arguments[1]) <= STORED && Math.abs((int) arguments[2]) <= STORED;
				yield isStored ? DhApiResult.createSuccess(columns) : DhApiResult.createFail("No data found.");
			}
			default -> throw new UnsupportedOperationException(method);
		});
	}

	@AfterEach
	void leave() {
		DhApi.Delayed.terrainRepo = null;
	}

	@Test
	void findsEveryChunkThatIsStored() {
		var takeover = new Takeover(null, new BorrowedChunk.World(biomes, 0, 32), PLAYER);
		var found = new HashSet<ChunkPos>();
		int asked = 0;
		while (!takeover.isDone()) {
			for (var chunk : takeover.next(PLAYER, found::contains)) {
				asked++;
				chunk.read(it -> {
					found.add(it.pos());
					return null;
				});
			}
		}

		assertEquals(0, refused);
		assertEquals((2 * STORED + 1) * (2 * STORED + 1), found.size());
		int perTile = (TileKey.SIDE / SIDE) * (TileKey.SIDE / SIDE);
		assertTrue(caches.size() <= asked / perTile, caches.size() + " caches for " + asked + " chunks");
	}
}
