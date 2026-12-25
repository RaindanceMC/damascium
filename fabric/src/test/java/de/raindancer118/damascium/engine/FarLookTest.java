package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.Details;
import de.raindancer118.damascium.Settings;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Together with look.glsl. See docs/proof/horizon.md, 8. */
class FarLookTest {
	private static final int PERIOD = 256;

	@TempDir
	Path folder;
	private Settings settings;
	private final float[] numbers = new float[4];

	@BeforeEach
	void makeSettings() {
		settings = new Settings(folder.resolve("damascium.properties"));
	}

	@Test
	void nothingChangesAtFirst() {
		FarLook.grade(settings, 128, numbers);
		assertArrayEquals(new float[] {1, 1, 0, 128}, numbers);
		FarLook.water(settings, numbers);
		assertEquals(1, numbers[0]);
		assertEquals(1, numbers[1]);
		FarLook.wave(settings, false, 0, 12, 34, 56, numbers);
		assertEquals(0, numbers[3]);
		assertEquals(1, FarLook.hazeReach(settings));
	}

	/** What distant.fsh makes of it, how much of the color is left. */
	private double passing(float start, double away) {
		FarLook.edge(settings, FarLook.fogEnd(settings, start, 1024), numbers);
		return (1 - smoothstep(start, FarLook.fogEnd(settings, start, 1024), away)) * (1 - smoothstep(numbers[0], numbers[1], away));
	}

	private static double smoothstep(double from, double to, double at) {
		double part = Math.clamp((at - from) / (to - from), 0, 1);
		return part * part * (3 - 2 * part);
	}

	@Test
	void hazeGrowsToTheEnd() {
		settings.horizon = 64;
		assertEquals(128, FarLook.fogStart(settings, 128));
		for (int start : new int[] {0, 128, 512}) {
			for (int haze : new int[] {30, 100, 200}) {
				settings.horizonHaze = haze;
				assertEquals(1, passing(start, start));
				assertEquals(1, passing(start, start + 1), 1e-4);
				for (int away = start + 1; away <= 1024; away++) {
					assertTrue(passing(start, away) <= passing(start, away - 1));
				}
				assertEquals(0, passing(start, 1024), 1e-6);
			}
		}
		settings.horizonHaze = 100;
		assertEquals(0.62, passing(128, 576), 0.01);
	}

	@Test
	void withoutHazeOnlyTheEndHasFog() {
		settings.horizon = 64;
		assertEquals(Details.NO_FOG, FarLook.fogEnd(settings, 1024, 1024));
		settings.horizonHaze = 0;
		assertEquals(Details.NO_FOG, FarLook.fogEnd(settings, 128, 1024));
		// Then the fog of Minecraft is left as it is, and nothing is added
		FarLook.edge(settings, 1024, numbers);
		assertEquals(0, smoothstep(numbers[0], numbers[1], 5000));
	}

	@Test
	void hazeStartsWhereThePlayerWants() {
		settings.horizonHazeStart = 0;
		assertEquals(0, FarLook.fogStart(settings, 128));
		assertEquals(0, FarLook.hazeStart(settings));
		settings.horizonHazeStart = 32;
		assertEquals(512, FarLook.fogStart(settings, 128));
		settings.horizonHazeStart = Settings.BEHIND_CHUNKS;
		assertTrue(FarLook.hazeStart(settings) < 0);
	}

	@Test
	void whoWantsNoFogGetsNone() {
		settings.horizon = 64;
		settings.fog = false;
		FarLook.edge(settings, Details.NO_FOG, numbers);
		assertEquals(0, smoothstep(numbers[0], numbers[1], 5000));
	}

	@Test
	void wavesStayWhereTheyAreInTheWorld() {
		settings.horizonWaves = 100;
		for (int size = 0; size < FarLook.WAVES; size++) {
			var here = new float[4];
			var there = new float[4];
			FarLook.wave(settings, false, size, 29_999_000.25, -17, 1000, here);
			FarLook.wave(settings, false, size, 29_999_100.25, -17, 1000, there);
			assertEquals((here[0] + 100.0 * here[2]) % PERIOD, there[0], 1e-3);
			assertEquals(here[1], there[1]);
			assertTrue(here[0] >= 0 && here[0] < PERIOD && here[1] >= 0 && here[1] < PERIOD);
		}
	}

	@Test
	void wavesMove() {
		settings.horizonWaves = 100;
		FarLook.wave(settings, false, 1, 0, 0, 10, numbers);
		// 18 blocks along (0.28, 0.96), in steps of 13
		assertEquals(PERIOD - 18 * 0.28 / 13, numbers[0], 1e-3);
		assertEquals(PERIOD - 18 * 0.96 / 13, numbers[1], 1e-3);
	}

	@Test
	void waterFarAwayHasWavesIfItHasSomeNearby() {
		FarLook.wave(settings, false, 0, 0, 0, 0, numbers);
		assertEquals(0, numbers[3]);
		FarLook.wave(settings, true, 0, 0, 0, 0, numbers);
		float usual = numbers[3];
		assertTrue(usual > 0);
		settings.horizonWaves = 100;
		FarLook.wave(settings, false, 0, 0, 0, 0, numbers);
		assertEquals(usual, numbers[3]);
	}

	/** Like damascium_height. */
	private static double height(int x, int z) {
		int mixed = ((x & 255) * 0x5F356495 ^ (z & 255) * (int) 3812015801L) * 0x5F356495;
		mixed = (mixed ^ mixed >>> 15) * (int) 2891336453L;
		return (mixed >>> 8) / 16777215.0;
	}

	/** Theorem 3. */
	@Test
	void wavesAreAsBrightAsNone() {
		assertEquals(1597334677, 0x5F356495);
		assertTrue(ShaderTexts.read("waves.glsl").contains("uvec2(1597334677u, 3812015801u)"));
		double alongX = 0;
		double alongZ = 0;
		double least = 1;
		double most = 0;
		for (int x = 0; x < PERIOD; x++) {
			for (int z = 0; z < PERIOD; z++) {
				double here = height(x, z);
				alongX += height(x + 1, z) - here;
				alongZ += height(x, z + 1) - here;
				least = Math.min(least, here);
				most = Math.max(most, here);
			}
		}
		assertEquals(0, alongX, 1e-6);
		assertEquals(0, alongZ, 1e-6);
		assertTrue(least < 0.01 && most > 0.99);
		// No slope is steeper than 1.5 along either axis
		settings.horizonWaves = 200;
		double darkest = 0;
		for (int size = 0; size < FarLook.WAVES; size++) {
			FarLook.wave(settings, false, size, 0, 0, 0, numbers);
			darkest += numbers[3] * 1.5 * Math.sqrt(2);
		}
		assertTrue(darkest < 1, "at most " + darkest);
	}
}
