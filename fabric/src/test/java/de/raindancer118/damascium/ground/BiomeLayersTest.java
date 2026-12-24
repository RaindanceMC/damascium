package de.raindancer118.damascium.ground;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.datafixers.util.Pair;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.IntToLongFunction;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class BiomeLayersTest {
	@BeforeAll
	static void prepare() {
		Planet.prepare();
	}

	private static Climate.Parameter range(Random random, int size) {
		long from = random.nextInt(2 * size + 1) - size;
		return new Climate.Parameter(from, random.nextInt(3) == 0 ? from : Math.min(size, from + random.nextInt(size)));
	}

	private static Climate.RTree<Integer> tree(Random random, int count, int size, int layers) {
		var depths = new ArrayList<Climate.Parameter>();
		for (int i = 0; i < layers; i++) {
			depths.add(range(random, size));
		}
		var list = new ArrayList<Pair<Climate.ParameterPoint, Integer>>();
		for (int i = 0; i < count; i++) {
			list.add(Pair.of(
					new Climate.ParameterPoint(range(random, size), range(random, size), range(random, size), range(random, size),
							depths.get(random.nextInt(layers)), range(random, size), random.nextInt(3) == 0 ? random.nextInt(size) : 0),
					i));
		}
		return Climate.RTree.create(list);
	}

	/** Goes up and down columns the way a chunk is filled. */
	private static <T> void compare(Climate.RTree<T> tree, Random random, int rounds, IntToLongFunction any) {
		var layers = BiomeLayers.of(tree);
		Climate.RTree.Leaf<T> last = null;
		Climate.RTree.Leaf<T> expected = null;
		for (int round = 0; round < rounds; round++) {
			var climates = new long[16][];
			for (int i = 0; i < 16; i++) {
				climates[i] = i > 0 && random.nextInt(3) == 0 ? climates[i - 1].clone()
						: new long[] {any.applyAsLong(0), any.applyAsLong(1), any.applyAsLong(2), any.applyAsLong(3), 0, any.applyAsLong(5),
							0};
			}
			var search = new BiomeLayers.Search<>(layers, climates, last);
			for (int i = 0; i < 400; i++) {
				int column = i & 15;
				long depth = any.applyAsLong(4);
				climates[column][4] = depth;
				expected = tree.root.search(climates[column], expected, Climate.RTree.Node::distance);
				last = search.find(column, depth);
				assertSame(expected, last);
			}
		}
	}

	@Test
	void findsWhatMinecraftFinds() {
		var random = new Random(118);
		for (int i = 0; i < 500; i++) {
			// The smaller the numbers, the more entries are equally close
			int size = i % 3 == 0 ? 2 : i % 3 == 1 ? 9 : 20_000;
			compare(tree(random, 1 + random.nextInt(i % 10 == 0 ? 400 : 30), size, 1 + random.nextInt(6)), random, 4,
					any -> random.nextInt(3 * size) - size - size / 2);
		}
	}

	@Test
	void findsTheBiomesOfTheOverworld() {
		var list = new ArrayList<Pair<Climate.ParameterPoint, Object>>();
		for (var entry : ((MultiNoiseBiomeSource) Planet.overworld(0).generator.getBiomeSource()).parameters().values()) {
			list.add(Pair.of(entry.getFirst(), new Object()));
		}
		assertTrue(list.size() > 7000);
		var tree = Climate.RTree.create(list);
		assertEquals(4, BiomeLayers.of(tree).layerCount());
		var random = new Random(7);
		compare(tree, random, 500, any -> random.nextInt(30_000) - 15_000);
		// Where the ranges touch
		compare(tree, random, 300, any -> {
			var entry = list.get(random.nextInt(list.size())).getFirst();
			var ranges = List
					.of(entry.temperature(), entry.humidity(), entry.continentalness(), entry.erosion(), entry.depth(), entry.weirdness())
					.get(any);
			return random.nextBoolean() ? ranges.min() : ranges.max();
		});
	}

	@Test
	void leavesStrangeNumbersToMinecraft() {
		var random = new Random(3);
		var tree = tree(random, 50, 20_000, 3);
		compare(tree, random, 500, any -> random.nextInt(9) == 0 ? random.nextInt() : random.nextInt(20_000));
		// What becomes of an infinite climate
		compare(tree, random, 500,
				any -> random.nextInt(9) == 0 ? random.nextBoolean() ? Long.MIN_VALUE : Long.MAX_VALUE : random.nextInt(20_000));
		assertTrue(BiomeLayers.isPossible(tree));
		var wide = new Climate.ParameterPoint(new Climate.Parameter(-40_000, 0), range(random, 5), range(random, 5), range(random, 5),
				range(random, 5), range(random, 5), 0);
		assertFalse(BiomeLayers.isPossible(Climate.RTree.create(List.of(Pair.of(wide, 1), Pair.of(wide, 2)))));
	}
}
