package de.raindancer118.damascium.memory;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

class QuadPoolTest {
	private static BakedQuad quad(Random random) {
		var corners = new int[32];
		corners[random.nextInt(32)] = random.nextInt(2);
		return new BakedQuad(corners, random.nextInt(2) - 1, Direction.values()[random.nextInt(2)], null, random.nextBoolean());
	}

	@Test
	void facesStayTheSameInTheSameOrder() {
		var random = new Random(3);
		var pool = new QuadPool();
		var different = new HashSet<BakedQuad>();
		for (int round = 0; round < 2000; round++) {
			var faces = new ArrayList<BakedQuad>();
			for (int i = random.nextInt(6); i > 0; i--) {
				faces.add(quad(random));
			}
			var shared = pool.share(faces);
			assertEquals(faces.size(), shared.size());
			for (int i = 0; i < faces.size(); i++) {
				var expected = faces.get(i);
				var got = shared.get(i);
				assertArrayEquals(expected.getVertices(), got.getVertices());
				assertEquals(expected.getTintIndex(), got.getTintIndex());
				assertEquals(expected.getDirection(), got.getDirection());
				assertEquals(expected.isShade(), got.isShade());
				different.add(got);
			}
		}
		// 33 kinds of corners, 2 tints, 2 sides, with and without shade
		assertEquals(33 * 2 * 2 * 2, different.size());
	}

	@Test
	void equalSidesAreOneMap() {
		var pool = new QuadPool();
		var first = new EnumMap<Direction, List<BakedQuad>>(Direction.class);
		var second = new EnumMap<Direction, List<BakedQuad>>(Direction.class);
		for (var side : Direction.values()) {
			first.put(side, new ArrayList<>(List.of(quad(new Random(1)))));
			second.put(side, new ArrayList<>(List.of(quad(new Random(1)))));
		}
		assertSame(pool.share(first), pool.share(second));
		assertEquals(6, pool.share(first).size());
		second.get(Direction.UP).clear();
		assertNotSame(pool.share(first), pool.share(second));
	}

	@Test
	void facesOfOtherModsAreLeftAlone() {
		var pool = new QuadPool();
		var one = new BakedQuad(new int[32], 0, Direction.UP, null, true) {
		};
		var two = new BakedQuad(new int[32], 0, Direction.UP, null, true) {
		};
		assertEquals(List.of(one, two), pool.share(List.of(one, two)));
	}

	/** Some mods bake faces that do not look into any direction. */
	@Test
	void facesWithoutSideAreSharedToo() {
		var pool = new QuadPool();
		var one = pool.share(List.of(new BakedQuad(new int[32], 0, null, null, true)));
		assertSame(one, pool.share(List.of(new BakedQuad(new int[32], 0, null, null, true))));
		assertNotSame(one, pool.share(List.of(new BakedQuad(new int[32], 0, Direction.UP, null, true))));
	}

	@Test
	void thePoolGoesWhenTheBakingEnds() {
		assertNull(Baking.pool());
		var pool = new QuadPool();
		Baking.with(pool, () -> assertSame(pool, Baking.pool()));
		assertNull(Baking.pool());
	}
}
