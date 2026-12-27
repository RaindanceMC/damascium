package de.raindancer118.damascium.duel;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;

/**
 * Compares pictures without what is hidden with one of every quad in view. The engine draws the first frame after a turn in another way
 * than the second one, and from the third one on it repeats what it found. So each of them is compared. Every other direction is drawn
 * without water, whose depth would hide that something below is missing.
 */
final class Proof {
	private static final int DIRECTIONS = 24;
	private static final int FRAMES = 3;
	/**
	 * One in so many pixels may have another color. Two blades of grass can be equally far away, and which one is seen then depends on the
	 * order they are drawn in. Only colors tell if a face is missing that lies on another one, like the green on the sides of grass blocks.
	 */
	private static final int PER_OTHER_COLOR = 2000;
	/** So many pixels are named if their depth differs. */
	private static final int MOST_PLACES = 20;
	/** Fewer different numbers than this are a picture of nothing. */
	private static final int FEWEST = 100;
	/** Beyond the render distance they are counted in blocks. */
	private static final int QUADS_PER_BLOCK = 32;

	/** One picture, and what else is known about it. */
	private static final class Frame {
		NativeImage image;
		/** One number for each pixel, null if nobody knows. */
		int[] depths;
		/** -1 if nobody knows. */
		long quads = -1;
		/** Beyond the render distance, in blocks. */
		int farQuads;
		String land;

		/** Of the last frame. */
		void take() {
			Duel.shoot(taken -> image = taken);
			farQuads = DrawnQuads.far();
			land = FarLand.now();
			if (Loader.isLoaded("damascium")) {
				Duel.awaited += 2;
				Depths.read(numbers -> {
					Duel.awaited--;
					depths = numbers;
				});
				DrawnQuads.read(all -> {
					Duel.awaited--;
					quads = all;
				});
			}
		}
	}

	private int views;
	private long different;
	private int worst;
	private long depths;
	private boolean isAnyUnknown;
	private boolean isAnyOther;
	private long quads;
	private long allQuads;
	private long farQuads;
	private long allFarQuads;

	private Proof() {}

	static void plan(Minecraft game, String key, float yaw, float pitch) {
		var proof = new Proof();
		Duel.step(1, () -> Duel.freeze(game));
		for (int i = 0; i < DIRECTIONS; i++) {
			proof.planView(game, key.replace('/', '-') + "-" + i, yaw + 137 * i, pitch, i % 2 == 1);
		}
		Duel.step(0, () -> {
			Duel.everything = null;
			Duel.isDry = false;
			Duel.unfreeze(game);
			System.out.println(proof.result(key));
		});
	}

	private void planView(Minecraft game, String name, float yaw, float pitch, boolean isDry) {
		var some = new ArrayList<Frame>();
		var whole = new Frame();
		Duel.step(0, () -> {
			Duel.everything = false;
			Duel.isDry = isDry;
			Duel.look(game, yaw);
			game.player.setXRot(pitch);
			Duel.isInARow = true;
		});
		for (int i = 0; i < FRAMES; i++) {
			boolean isLast = i == FRAMES - 1;
			Duel.step(0, () -> {
				var frame = new Frame();
				some.add(frame);
				frame.take();
				Duel.isInARow = !isLast;
				Duel.everything = isLast;
			});
		}
		Duel.step(0, whole::take);
		Duel.step(0, () -> compare(name, some, whole));
	}

	private void compare(String name, List<Frame> some, Frame whole) {
		views++;
		boolean isWholeWanted = Duel.KEEP;
		long most = 0;
		int mostFar = 0;
		for (int i = 0; i < FRAMES; i++) {
			var frame = some.get(i);
			var called = name + "-without" + (i == 0 ? "" : "-" + (i + 1));
			compareDepths(called, frame.depths, whole);
			isAnyUnknown |= frame.quads < 0 || whole.quads < 0;
			most = Math.max(most, frame.quads);
			mostFar = Math.max(mostFar, frame.farQuads);
			if (!frame.land.equals(whole.land)) {
				System.out.println("DUEL %s FAILED, the land far away has changed: %s, then %s".formatted(called, frame.land, whole.land));
			}
			int count = differing(frame.image.getPixels(), whole.image.getPixels());
			different += count;
			worst = Math.max(worst, count);
			isAnyOther |= (long) count * PER_OTHER_COLOR > (long) whole.image.getWidth() * whole.image.getHeight();
			if (count > 0 || Duel.KEEP) {
				isWholeWanted = true;
				Duel.save(frame.image, called);
			} else {
				frame.image.close();
			}
		}
		quads += most;
		allQuads += whole.quads;
		farQuads += mostFar;
		allFarQuads += whole.farQuads;
		// A picture of nothing would always be right
		if (Arrays.stream(whole.image.getPixels()).distinct().limit(FEWEST).count() < FEWEST) {
			System.out.println("DUEL " + name + " FAILED, there is nothing in the picture");
		}
		if (isWholeWanted) {
			Duel.save(whole.image, name + "-with");
		} else {
			whole.image.close();
		}
	}

	private static int differing(int[] some, int[] whole) {
		int count = 0;
		for (int i = 0; i < whole.length; i++) {
			count += some[i] != whole[i] ? 1 : 0;
		}
		return count;
	}

	/** They do not depend on the order of the faces, so there is a hole if any of them differs. */
	private void compareDepths(String name, int[] some, Frame whole) {
		if (some == null || whole.depths == null) {
			isAnyUnknown = true;
			return;
		}
		int width = whole.image.getWidth();
		for (int i = 0; i < some.length; i++) {
			if (some[i] != whole.depths[i] && depths++ < MOST_PLACES) {
				System.out
						.println("DUEL %s depth of column %d, row %d from below: %.9f, and %.9f with everything".formatted(name, i % width,
								i / width, Float.intBitsToFloat(some[i]), Float.intBitsToFloat(whole.depths[i])));
			}
		}
		if (Arrays.stream(whole.depths).distinct().limit(FEWEST).count() < FEWEST) {
			System.out.println("DUEL " + name + " FAILED, there is nothing in the depth");
		}
	}

	private String result(String key) {
		var pixels = "DUEL %-22s %d views, every other one without water, %d pixels differ, at most %d in one".formatted(key, views,
				different, worst);
		if (!Loader.isLoaded("damascium")) {
			return pixels;
		}
		var far = allFarQuads == 0 ? ""
				: ", far away %,d instead of %,d".formatted(farQuads * QUADS_PER_BLOCK, allFarQuads * QUADS_PER_BLOCK);
		return pixels + ", %d depths differ, %,d quads instead of %,d%s%s, %s".formatted(depths, quads, allQuads, far, verdict(),
				Switches.sections());
	}

	private String verdict() {
		if (isAnyUnknown) {
			return ", FAILED, nobody knows all of that";
		}
		// Two pictures drawn in the same way would always be alike
		if (allQuads <= quads || allFarQuads > 0 && allFarQuads <= farQuads) {
			return ", FAILED, that is not everything";
		}
		return depths > 0 ? ", FAILED, there is a hole in the terrain" : isAnyOther ? ", FAILED, too many colors differ" : "";
	}
}
