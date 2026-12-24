package de.raindancer118.damascium.world;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.IdMapper;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * What drawing places for mobs and for growing blocks costs in many chunks: -Dchunks.time=true. Drawing all of the latter at once gained
 * nothing.
 */
@EnabledIfSystemProperty(named = "chunks.time", matches = "true")
class ChunkTimeTest {
	private static final int KINDS = 4;
	private static final int SPEED = 3;
	private long sink;

	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void measure() {
		var random = new Random(9);
		var chunks = new ArrayList<ChunkAccess>();
		for (int i = 0; i < 3000; i++) {
			chunks.add(ground(random, i));
		}
		var ways = List.of("minecraft", "draws", "ahead");
		for (int run = 0; run < 5 * ways.size(); run++) {
			var way = ways.get(run % ways.size());
			var times = new long[100];
			for (int tick = 0; tick < times.length; tick++) {
				Collections.shuffle(chunks, random);
				long start = System.nanoTime();
				tick(chunks, way, tick);
				times[tick] = System.nanoTime() - start;
			}
			Arrays.sort(times);
			System.out.println(String.format(Locale.ROOT, "CHUNKS %s: %.0f ns per chunk, fastest tenth %.0f", way, times[50] / 3000.0,
					times[10] / 3000.0));
		}
		System.out.println("CHUNKS " + sink);
	}

	/** One in each chunk and tick, like snow and lightning ask for them. */
	@Test
	void biomes() {
		var random = new Random(9);
		var ids = new IdMapper<Holder<Biome>>();
		for (int i = 0; i < 50; i++) {
			ids.add(Holder.direct(null));
		}
		int size = 56;
		for (int cells : new int[] {16, 64, 256}) {
			BiomeManager.NoiseBiomeSource source = (x, y, z) -> ids
					.byId(Math.floorMod(Math.floorDiv(x, cells) * 7 + Math.floorDiv(z, cells) * 13, 50));
			var chunks = new Long2ObjectLinkedOpenHashMap<ChunkAccess>();
			var places = new ArrayList<BlockPos>();
			for (int i = 0; i < size * size; i++) {
				int x = i % size, z = i / size;
				chunks.put(ChunkPos.asLong(x, z), Chunks.biomes(ids, source, x, z));
				if (x > 0 && z > 0 && x < size - 1 && z < size - 1) {
					places.add(new BlockPos((x << 4) + random.nextInt(16), random.nextInt(60) - 20, (z << 4) + random.nextInt(16)));
				}
			}
			var minecraft = new BiomeManager((x, y, z) -> chunks.get(ChunkPos.asLong(x >> 2, z >> 2)).getNoiseBiome(x, y, z), 118);
			for (int run = 0; run < 8; run++) {
				boolean ours = run % 2 != 0;
				var times = new long[200];
				for (int tick = 0; tick < times.length; tick++) {
					Collections.shuffle(places, random);
					long start = System.nanoTime();
					for (var pos : places) {
						var only = ours ? SingleBiome.find((x, z) -> chunks.get(ChunkPos.asLong(x, z)), pos.getX(), pos.getY(), pos.getZ())
								: null;
						sink += System.identityHashCode(only == null ? minecraft.getBiome(pos) : only);
					}
					times[tick] = System.nanoTime() - start;
				}
				Arrays.sort(times);
				System.out.println(String.format(Locale.ROOT, "BIOMES of %d blocks, %s: %.0f ns, fastest tenth %.0f", cells * 4,
						ours ? "ours" : "minecraft", (double) times[100] / places.size(), (double) times[20] / places.size()));
			}
		}
	}

	/** Stone with ores, grass on top and some lava below. */
	private static ChunkAccess ground(Random random, int x) {
		var chunk = Chunks.full(Blocks.STONE.defaultBlockState(), x, 0);
		var sections = chunk.getSections();
		var ores = List.of(Blocks.COAL_ORE, Blocks.DEEPSLATE, Blocks.DIORITE, Blocks.IRON_ORE, Blocks.AIR, Blocks.GRAVEL);
		for (int i = 0; i < sections.length; i++) {
			for (int k = 0; k < 600; k++) {
				sections[i].setBlockState(random.nextInt(16), random.nextInt(16), random.nextInt(16),
						ores.get(random.nextInt(ores.size())).defaultBlockState());
			}
			for (int k = random.nextInt(60) - 20; k > 0; k--) {
				sections[i].setBlockState(random.nextInt(16), random.nextInt(16), random.nextInt(16),
						(i > 3 ? Blocks.GRASS_BLOCK : Blocks.LAVA).defaultBlockState());
			}
		}
		chunk.getHeight(Heightmap.Types.WORLD_SURFACE, 0, 0);
		return chunk;
	}

	private void tick(List<ChunkAccess> chunks, String way, int seed) {
		var random = new LegacyRandomSource(seed);
		var draws = new SpawnDraws();
		boolean ours = !way.equals("minecraft");
		int value = seed;
		Iterator<ChunkAccess> all = chunks.iterator();
		if (way.equals("ahead")) {
			all = new ChunkPrefetch<>(chunks, all, chunk -> chunk, chunk -> true, chunk -> {
			});
		}
		while (all.hasNext()) {
			var chunk = all.next();
			draws.beginChunk();
			for (int i = 0; i < KINDS; i++) {
				if (!ours || !draws.skip(chunk, random)) {
					int x = random.nextInt(16), z = random.nextInt(16);
					var pos = new BlockPos(x, Mth.randomBetweenInclusive(random, Chunks.bottom(chunk),
							chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) + 1), z);
					sink += chunk.getBlockState(pos).isRedstoneConductor(chunk, pos) ? 1 : 2;
				}
			}
			var sections = chunk.getSections();
			for (var section : sections) {
				if (!section.isRandomlyTicking()) {
					continue;
				}
				for (int i = 0; i < SPEED; i++) {
					value = value * 3 + 1013904223;
					int place = value >> 2;
					var state = section.getBlockState(place & 15, place >> 16 & 15, place >> 8 & 15);
					sink += state.isRandomlyTicking() || state.getFluidState().isRandomlyTicking() ? 1 : 2;
				}
			}
		}
	}
}
