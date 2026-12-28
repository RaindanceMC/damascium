package de.raindancer118.damascium.quality;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.Details;
import de.raindancer118.damascium.Settings;
import net.minecraft.client.renderer.fog.FogData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class DistanceFogTest {
	private final Settings settings = Settings.get();

	@AfterEach
	void defaults() {
		settings.fog = true;
		settings.fogStart = 100;
	}

	/** @return start and end of the fog around the player, and of the one at the end of the view */
	private float[] fog(float start, float end) {
		var fog = new FogData();
		fog.environmentalStart = start;
		fog.environmentalEnd = end;
		fog.renderDistanceStart = 230.4F;
		fog.renderDistanceEnd = 256;
		DistanceFog.change(fog, settings);
		return new float[] {fog.environmentalStart, fog.environmentalEnd, fog.renderDistanceStart, fog.renderDistanceEnd};
	}

	@Test
	void nothingHappensAtFirst() {
		assertArrayEquals(new float[] {0, 1024, 230.4F, 256}, fog(0, 1024));
	}

	@Test
	void itCanBeginEarlier() {
		settings.fogStart = 50;
		assertArrayEquals(new float[] {0, 1024, 115.2F, 256}, fog(0, 1024));
	}

	/** With 128 chunks the haze of the overworld would hide everything behind the 64th. */
	@Test
	void hazeGrowsWithTheView() {
		for (int chunks : new int[] {33, 64, 128}) {
			for (float end : new float[] {1024, 768}) {
				var fog = new FogData();
				fog.environmentalStart = -160;
				fog.environmentalEnd = end;
				fog.renderDistanceEnd = 16 * chunks;
				DistanceFog.change(fog, settings);
				assertEquals((512 + 160) / (end + 160),
						(16 * chunks - fog.environmentalStart) / (fog.environmentalEnd - fog.environmentalStart),
						1E-5F);
			}
			var nether = new FogData();
			nether.environmentalStart = 10;
			nether.environmentalEnd = 96;
			nether.renderDistanceEnd = 16 * chunks;
			DistanceFog.change(nether, settings);
			assertEquals(10, nether.environmentalStart);
			assertEquals(96, nether.environmentalEnd);
		}
	}

	/** Minecraft goes a fifth of the way to the thicker fog of rain with every tick, and after a hitch far beyond it. */
	@Test
	void fogOfRainNeverOvershoots() {
		for (float ticks : new float[] {0, 0.1F, 1, 4.9F, 5, 7, 11, 60}) {
			float after = 0.25F + (1 - 0.25F) * DistanceFog.ticksOfRain(ticks) * 0.2F;
			assertTrue(after >= 0.25F && after <= 1, ticks + " ticks lead to " + after);
		}
		assertEquals(1.5F, DistanceFog.ticksOfRain(1.5F));
	}

	private float[] fogWithLand(float end) {
		return fogWithLand(0, end);
	}

	private float[] fogWithLand(float start, float end) {
		var fog = new FogData();
		fog.environmentalStart = start;
		fog.environmentalEnd = end;
		fog.renderDistanceStart = 960;
		fog.renderDistanceEnd = 1024;
		DistanceFog.changeWithLand(fog, settings, 256);
		return new float[] {fog.environmentalStart, fog.environmentalEnd, fog.renderDistanceStart, fog.renderDistanceEnd};
	}

	@Test
	void withLandTheHazeBeginsBehindTheChunks() {
		// 256 + (1024 - 256) * 1.2
		assertArrayEquals(new float[] {256, 1177.6F, 960, 1024}, fogWithLand(1024), 1E-3F);
		assertArrayEquals(new float[] {192, 883.2F, 960, 1024}, fogWithLand(768), 1E-3F);
	}

	/** @return how much of the fog is in front of something so far away */
	private static float thickness(float start, float end, float distance) {
		return Math.clamp((distance - start) / (end - start), 0, 1);
	}

	/** Rain moves the haze closer until it begins 160 blocks behind the player. */
	@Test
	void withLandTheRainIsAsHazyAroundThePlayer() {
		float before = 0;
		for (int step = 0; step <= 100; step++) {
			float rain = step / 100F;
			var fog = fogWithLand(-160 * rain, 1024 - 256 * rain);
			// It comes slowly, and nowhere it gets thinner while the rain gets stronger
			float atTheEdge = thickness(fog[0], fog[1], 256);
			assertTrue(atTheEdge >= before && atTheEdge < before + 0.01F, before + " to " + atTheEdge + " at " + rain);
			before = atTheEdge;
		}
		var fog = fogWithLand(-160, 768);
		assertEquals(thickness(-160, 768, 0), thickness(fog[0], fog[1], 0), 1E-5F);
		assertEquals(thickness(-160, 768, 256), before, 0.05F);
	}

	@Test
	void withLandWhatHidesSomethingStays() {
		assertArrayEquals(new float[] {0, 96, 960, 1024}, fogWithLand(96));
		settings.fog = false;
		assertArrayEquals(new float[] {Details.NO_FOG, Details.NO_FOG, Details.NO_FOG, Details.NO_FOG}, fogWithLand(1024));
	}

	@Test
	void whatHidesSomethingStays() {
		settings.fog = false;
		// Rain moves the end of the haze from 1024 to 768
		for (float end : new float[] {1024, 768}) {
			for (float at : fog(0, end)) {
				assertTrue(at > 100_000);
			}
		}
		// The Nether, a boss, water, blindness
		for (float end : new float[] {96, 40, 5}) {
			var fog = fog(2, end);
			assertEquals(2, fog[0]);
			assertEquals(end, fog[1]);
			assertTrue(fog[2] > 100_000);
		}
	}
}
