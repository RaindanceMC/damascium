package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import java.util.stream.IntStream;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

/** Lemma 38 of docs/PROOF.md */
class ShadowCastersTest {
	private final Random random = new Random(118);

	private Section[] world(int count, int width) {
		return IntStream.range(0, count)
				.mapToObj(home -> new Section(home, random.nextInt(-width, width), random.nextInt(-4, 20), random.nextInt(-width, width)))
				.toArray(Section[]::new);
	}

	/** Whatever the test on the graphics card would keep is in the list. */
	@Test
	void nothingWithinReachIsMissing() {
		int left = 0;
		for (int round = 0; round < 300; round++) {
			var world = world(2000, 20);
			var camera = new Vec3(random.nextDouble(-40, 40), random.nextDouble(-60, 300), random.nextDouble(-40, 40));
			float reach = random.nextFloat() * 200;
			var casters = new ShadowCasters();
			assertTrue(casters.update(IntStream.range(0, world.length).toArray(), home -> world[home], camera, Rays.Light.sections(reach),
					null));
			var kept = IntStream.of(casters.entries).map(ShadowCasters::home).boxed().toList();
			for (var section : world) {
				var box = section.box.move(-camera.x, -camera.y, -camera.z).inflate(reach);
				assertTrue(!box.contains(0, 0, 0) || kept.contains(section.slot));
			}
			left += world.length - casters.entries.length;
		}
		assertTrue(left > 100_000);
	}

	@Test
	void onlyThoseInTheLightCountIfAnybodyKnows() {
		var world = world(70, 2);
		var casters = new ShadowCasters();
		int[] listed = {3, 4, 5, 68};
		casters.update(listed, home -> world[home], Vec3.ZERO, 1000,
				new Rays.Found(new long[] {1L << 4, 1L << 4}, new long[] {0, 1L << 4}));
		assertArrayEquals(new int[] {4, 68 | 1 << 31}, casters.entries);
		assertEquals(68, ShadowCasters.home(casters.entries[1]));
		casters.update(listed, home -> home == 4 ? null : world[home], Vec3.ZERO, 1000, null);
		assertArrayEquals(new int[] {3, 5, 68}, IntStream.of(casters.entries).map(ShadowCasters::home).toArray());
	}

	@Test
	void itIsOnlyMadeAgainIfThatChangesAnything() {
		var world = world(100, 3);
		int[] all = IntStream.range(0, 100).toArray();
		var casters = new ShadowCasters();
		var camera = new Vec3(8, 70, 8);
		assertTrue(casters.update(all, home -> world[home], camera, 4, null));
		assertFalse(casters.update(all, home -> world[home], camera.add(7, 3, -7), 4, null));
		assertTrue(casters.update(all, home -> world[home], camera.add(8, 0, 0), 4, null));
		assertTrue(casters.update(all, home -> world[home], camera, 5, null));
		assertTrue(casters.update(all, home -> world[home], camera, 5, new Rays.Found(new long[2], new long[2])));
		assertTrue(casters.update(all.clone(), home -> world[home], camera, 5, null));
	}
}
