package de.raindancer118.damascium.ui;

import java.util.Arrays;
import java.util.Random;
import org.joml.Vector4f;

/**
 * The steel behind the loading screen, whose pattern grows with the real progress: every step is one blow of the hammer, which glows, sinks
 * in and cools down.
 */
public final class SteelForge {
	/** The sheet in units of its own. It grows with the window until that is full. */
	static final float WIDTH = 1280;
	static final float HEIGHT = 720;
	private static final int BLOWS = 14;
	private static final float SINK_SECONDS = 0.18F;
	private static final float COOLING_SECONDS = 0.9F;
	/** Long enough ago for a blow to be cold. */
	private static final long COLD_NANOS = 60_000_000_000L;
	/** Around the middle of the sheet. */
	private static final float[][] PLACES = scatterBlows();
	/** The title screen shows the steel the loading screen has forged. */
	static final SteelForge FINISHED = new SteelForge();

	static {
		FINISHED.setProgress(1);
		FINISHED.coolDown();
	}

	private final long[] struckAt = new long[BLOWS];
	private int count;

	/** Spreads them evenly: each one goes to that of 40 random places which is farthest from all others and from the logo in the middle. */
	private static float[][] scatterBlows() {
		var random = new Random(118);
		var places = new float[BLOWS][];
		for (int i = 0; i < BLOWS; i++) {
			float farthest = -1;
			for (int attempt = 0; attempt < 40; attempt++) {
				float x = (random.nextFloat() - 0.5F) * (WIDTH - 40);
				float y = (random.nextFloat() - 0.5F) * (HEIGHT - 80);
				float room = (float) Math.hypot(x, y * 1.3F) - 130;
				for (int j = 0; j < i; j++) {
					room = Math.min(room, (float) Math.hypot(x - places[j][0], y - places[j][1]));
				}
				if (room > farthest) {
					farthest = room;
					places[i] = new float[] {x, y};
				}
			}
		}
		return places;
	}

	/** @param progress from 0 to 1. A blow that was struck stays, even if it goes back */
	public void setProgress(float progress) {
		int reached = Math.min(BLOWS, (int) (progress * BLOWS + 0.001F));
		while (count < reached) {
			struckAt[count++] = System.nanoTime();
		}
	}

	private void coolDown() {
		Arrays.fill(struckAt, System.nanoTime() - COLD_NANOS);
	}

	/** @return for each blow its place, how deep it is and how hot, as steel.fsh wants them */
	Vector4f[] blows() {
		long now = System.nanoTime();
		var blows = new Vector4f[count];
		for (int i = 0; i < count; i++) {
			float age = (now - struckAt[i]) / 1e9F;
			float left = 1 - Math.min(1, age / SINK_SECONDS);
			float depth = 1 - left * left * left;
			float heat = age > 6 * COOLING_SECONDS ? 0 : (float) Math.exp(-age / COOLING_SECONDS);
			blows[i] = new Vector4f(PLACES[i][0], PLACES[i][1], depth, heat);
		}
		return blows;
	}
}
