package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.seibel.distanthorizons.api.interfaces.block.IDhApiBiomeWrapper;
import com.seibel.distanthorizons.api.interfaces.block.IDhApiBlockStateWrapper;
import com.seibel.distanthorizons.api.objects.data.DhApiTerrainDataPoint;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.function.BiFunction;
import net.minecraft.core.Registry;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Takes the place of Distant Horizons and hands over columns as it does. */
class BorrowedChunkTest {
	private static final int SIDE = ChunkScan.SIDE;
	private static final int BOTTOM = -64;
	private static final int HEIGHT = 128;
	private static final int OPEN_SKY = 0xF0;
	/** Any two biomes. */
	private static final int PLAINS = 3;
	private static final int DESERT = 7;

	private static Registry<Biome> biomes;
	private static IDhApiBiomeWrapper plains;
	private static IDhApiBiomeWrapper desert;

	@BeforeAll
	static void load() {
		biomes = AllBiomes.load(false);
		plains = wrap(IDhApiBiomeWrapper.class, biomes.wrapAsHolder(biomes.byId(PLAINS)), false);
		desert = wrap(IDhApiBiomeWrapper.class, biomes.wrapAsHolder(biomes.byId(DESERT)), false);
	}

	/** Theirs hand out what they wrap, and know whether it is air. */
	static <T> T wrap(Class<T> type, Object inside, boolean isAir) {
		return answer(type, (method, arguments) -> switch (method) {
			case "getWrappedMcObject" -> inside;
			case "isAir" -> isAir;
			default -> throw new UnsupportedOperationException(method);
		});
	}

	/** @param answers takes the name of a method and what it is called with */
	static <T> T answer(Class<T> type, BiFunction<String, Object[], Object> answers) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type},
				(proxy, method, arguments) -> answers.apply(method.getName(), arguments)));
	}

	private static DhApiTerrainDataPoint point(BlockState state, IDhApiBiomeWrapper biome, int from, int to, int sky, int block) {
		return DhApiTerrainDataPoint.create((byte) 0, block, sky, from, to, wrap(IDhApiBlockStateWrapper.class, state, state.isAir()),
				biome);
	}

	private static DhApiTerrainDataPoint[][][] everywhere(DhApiTerrainDataPoint... column) {
		var columns = new DhApiTerrainDataPoint[SIDE][SIDE][];
		for (var row : columns) {
			Arrays.fill(row, column);
		}
		return columns;
	}

	private static BorrowedChunk.World world() {
		return new BorrowedChunk.World(biomes, BOTTOM, HEIGHT);
	}

	@Test
	void findsEachBlockWhereItWas() {
		var stone = Blocks.STONE.defaultBlockState();
		var columns = everywhere(point(stone, plains, BOTTOM, 0, 0, 3));
		columns[5][9] = new DhApiTerrainDataPoint[] {point(Blocks.AIR.defaultBlockState(), desert, 2, 40, 15, 0),
			point(Blocks.SANDSTONE.defaultBlockState(), desert, 0, 2, 7, 1), point(stone, plains, BOTTOM, 0, 0, 3)};

		var chunk = BorrowedChunk.of(columns, world()).orElseThrow();

		assertEquals(HEIGHT, chunk.height());
		assertEquals(Block.getId(stone), chunk.state(5, -BOTTOM - 1, 9));
		assertEquals(Block.getId(Blocks.SANDSTONE.defaultBlockState()), chunk.state(5, -BOTTOM, 9));
		assertEquals(Block.getId(Blocks.SANDSTONE.defaultBlockState()), chunk.state(5, -BOTTOM + 1, 9));
		assertEquals(0, chunk.state(5, -BOTTOM + 2, 9));
		assertEquals(0, chunk.state(9, -BOTTOM, 5), "x and z changed places");
		assertEquals(3, chunk.light(5, 0, 9));
		assertEquals(7 << 4 | 1, chunk.light(5, -BOTTOM, 9));
		assertEquals(OPEN_SKY, chunk.light(5, HEIGHT - 1, 9), "nobody said anything about it");
	}

	@Test
	void takesTheBiomeOfTheHighestBlock() {
		var columns = everywhere(point(Blocks.STONE.defaultBlockState(), plains, BOTTOM, 0, 0, 0),
				point(Blocks.SAND.defaultBlockState(), desert, 0, 4, 15, 0),
				point(Blocks.AIR.defaultBlockState(), plains, 4, 60, 15, 0));

		var chunk = BorrowedChunk.of(columns, world()).orElseThrow();

		assertEquals(DESERT, chunk.biome(3, 0, 12));
	}

	/** A server may have another height than the world that was stored. */
	@Test
	void leavesOutWhatIsOutsideOfTheWorld() {
		var stone = Blocks.STONE.defaultBlockState();
		var chunk = BorrowedChunk.of(everywhere(point(stone, plains, BOTTOM - 100, BOTTOM + HEIGHT + 100, 0, 0)), world()).orElseThrow();

		assertEquals(Block.getId(stone), chunk.state(0, 0, 0));
		assertEquals(Block.getId(stone), chunk.state(SIDE - 1, HEIGHT - 1, SIDE - 1));
	}

	@Test
	void isNothingWithoutAllColumns() {
		var columns = everywhere(point(Blocks.STONE.defaultBlockState(), plains, BOTTOM, 0, 0, 0));
		columns[15][15] = new DhApiTerrainDataPoint[0];

		assertTrue(BorrowedChunk.of(columns, world()).isEmpty());
		assertTrue(BorrowedChunk.of(new DhApiTerrainDataPoint[0][][], world()).isEmpty());
	}
}
