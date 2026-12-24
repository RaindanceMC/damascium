package de.raindancer118.damascium.shading;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Objects;
import java.util.Random;
import org.junit.jupiter.api.Test;

class SkyBehindTerrainTest {
	private static final int BUFFERS = 4;
	private static final int PIXELS = 12;
	private static final int LAYERS = 3;
	private static final int FAR = Integer.MAX_VALUE;

	/** Numbers stand for everything that led to them. */
	private static final class Picture {
		final int[][] colors = new int[PIXELS][BUFFERS];
		final int[] depth = new int[PIXELS];

		Picture() {
			Arrays.fill(depth, FAR);
		}

		/**
		 * @param reads one bit for each buffer
		 * @return what a program makes of its number and all it looks at, also of the pixel beside it
		 */
		int look(int program, int pixel, int reads, boolean readsDepth) {
			int seen = Objects.hash(program, pixel);
			for (int at : new int[] {pixel, (pixel + 1) % PIXELS}) {
				for (int buffer = 0; buffer < BUFFERS; buffer++) {
					seen = (reads >> buffer & 1) == 0 ? seen : Objects.hash(seen, colors[at][buffer]);
				}
				seen = readsDepth ? Objects.hash(seen, depth[at]) : seen;
			}
			return seen;
		}

		void draw(int pixel, int buffers, int color) {
			for (int buffer = 0; buffer < BUFFERS; buffer++) {
				if ((buffers >> buffer & 1) != 0) {
					colors[pixel][buffer] = Objects.hash(color, buffer);
				}
			}
		}
	}

	private record Pack(int sky, int distant, int[] terrain, int skyReads, int otherReads, boolean skyReadsDepth, boolean otherReadsDepth,
			int[][] faces, boolean[] isDistant) {
		static Pack random(Random random) {
			var terrain = new int[LAYERS];
			Arrays.setAll(terrain, layer -> bits(random, 5) | 1);
			var faces = new int[LAYERS][PIXELS];
			for (var layer : faces) {
				Arrays.setAll(layer, pixel -> random.nextInt(3) == 0 ? FAR : random.nextInt(5));
			}
			var isDistant = new boolean[PIXELS];
			for (int pixel = 0; pixel < PIXELS; pixel++) {
				isDistant[pixel] = random.nextBoolean();
			}
			return new Pack(bits(random, 2) | 1, bits(random, 2), terrain, bits(random, 1), bits(random, 1), random.nextInt(4) == 0,
					random.nextInt(4) == 0,
					faces, isDistant);
		}

		private static int bits(Random random, int often) {
			int bits = 0;
			for (int buffer = 0; buffer < BUFFERS; buffer++) {
				bits |= random.nextInt(6) < often ? 1 << buffer : 0;
			}
			return bits;
		}

		int coveredByAll() {
			return Arrays.stream(terrain).reduce(-1, (one, other) -> one & other);
		}

		/**
		 * The depth before the sky or behind it, then the colors of all that is nearest. Far terrain comes in between and leaves nothing
		 * useful where the depth is there already. Another program looks at everything after each step.
		 */
		Picture draw(boolean early) {
			var picture = new Picture();
			int others = 0;
			if (early) {
				depth(picture);
			}
			var before = picture.colors.clone();
			Arrays.setAll(before, pixel -> before[pixel].clone());
			var sky = new int[PIXELS];
			Arrays.setAll(sky, pixel -> picture.look(1, pixel, skyReads, skyReadsDepth));
			for (int pixel = 0; pixel < PIXELS; pixel++) {
				if (picture.depth[pixel] == FAR) {
					picture.draw(pixel, this.sky, sky[pixel]);
				}
			}
			others = watch(picture, others);
			for (int pixel = 0; pixel < PIXELS; pixel++) {
				if (isDistant[pixel]) {
					picture.draw(pixel, distant, picture.depth[pixel] == FAR ? Objects.hash(3, pixel) : 0);
				}
			}
			others = watch(picture, others);
			if (!early) {
				depth(picture);
			}
			for (int layer = 0; layer < LAYERS; layer++) {
				for (int pixel = 0; pixel < PIXELS; pixel++) {
					if (faces[layer][pixel] != FAR && faces[layer][pixel] <= picture.depth[pixel]) {
						picture.draw(pixel, terrain[layer], Objects.hash(others, layer, pixel));
					}
				}
			}
			return picture;
		}

		private int watch(Picture picture, int before) {
			int seen = before;
			for (int pixel = 0; pixel < PIXELS; pixel++) {
				seen = Objects.hash(seen, picture.look(2, pixel, otherReads, otherReadsDepth));
			}
			return seen;
		}

		private void depth(Picture picture) {
			for (var layer : faces) {
				Arrays.setAll(picture.depth, pixel -> Math.min(picture.depth[pixel], layer[pixel]));
			}
		}
	}

	@Test
	void nobodyMissesTheSkyOrFarTerrain() {
		var random = new Random(118);
		int allowed = 0;
		int different = 0;
		for (int round = 0; round < 20000; round++) {
			var pack = Pack.random(random);
			var usual = pack.draw(false);
			var early = pack.draw(true);
			int read = pack.skyReads | pack.otherReads;
			if (SkyBehindTerrain.isSafe(pack.sky, pack.coveredByAll(), read, pack.skyReadsDepth || pack.otherReadsDepth)
					&& SkyBehindTerrain.isSafe(pack.distant, pack.coveredByAll(), read, false)) {
				allowed++;
				assertArrayEquals(usual.depth, early.depth);
				assertArrayEquals(usual.colors, early.colors);
			} else if (!Arrays.deepEquals(usual.colors, early.colors)) {
				different++;
			}
		}
		assertTrue(allowed > 1000, "Only " + allowed + " packs could do it");
		assertTrue(different > 5000, "The conditions are not needed, only " + different + " packs looked different without them");
	}
}
