package de.raindancer118.damascium.ui;

import java.util.Random;
import org.joml.Vector4f;

/** The steel behind the loading screen. Every step of the real progress is one blow. */
public final class SteelForge {
	static final int BLOWS = 14;
	private static final float SINK_SECONDS = 0.18F;
	private static final float COOLING_SECONDS = 0.9F;
	private static final float[][] PLACES = places();
	/** The title screen shows the steel the loading screen has forged. */
	static final SteelForge FINISHED = new SteelForge();

	static {
		FINISHED.progress(1);
		FINISHED.rest();
	}

	private final long[] struck = new long[BLOWS];
	private int count;

	/** Spread evenly, but keeps the middle free for the D. */
	private static float[][] places() {
		var random = new Random(118);
		var places = new float[BLOWS][];
		for (int i = 0; i < BLOWS; i++) {
			float farthest = -1;
			for (int attempt = 0; attempt < 40; attempt++) {
				float x = (random.nextFloat() - 0.5F) * 1240;
				float y = (random.nextFloat() - 0.5F) * 640;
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

	public void progress(float progress) {
		int reached = Math.min(BLOWS, (int) (progress * BLOWS + 0.001F));
		while (count < reached) {
			struck[count++] = System.nanoTime();
		}
	}

	private void rest() {
		java.util.Arrays.fill(struck, System.nanoTime() - 60_000_000_000L);
	}

	Vector4f[] blows() {
		long now = System.nanoTime();
		var blows = new Vector4f[count];
		for (int i = 0; i < count; i++) {
			float age = (now - struck[i]) / 1e9F;
			float sunk = Math.min(1, age / SINK_SECONDS);
			sunk = 1 - (1 - sunk) * (1 - sunk) * (1 - sunk);
			float heat = age > 6 * COOLING_SECONDS ? 0 : (float) Math.exp(-age / COOLING_SECONDS);
			blows[i] = new Vector4f(PLACES[i][0], PLACES[i][1], sunk, heat);
		}
		return blows;
	}
}
