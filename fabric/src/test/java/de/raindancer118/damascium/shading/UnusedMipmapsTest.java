package de.raindancer118.damascium.shading;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.shading.UnusedMipmaps.Look;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import org.junit.jupiter.api.Test;

class UnusedMipmapsTest {
	private static final int BUFFERS = 3;

	/**
	 * @param made which buffers get their smaller sizes first.
	 * @param drawn the one it draws into, in the other texture
	 */
	private record Step(boolean[] made, Look[] looks, boolean[] sides, int drawn) {}

	/** What the full and the smaller sizes hold, as numbers, and whether the filter lets anybody at the smaller ones. */
	private static final class Textures {
		final int[][] full = new int[2][BUFFERS];
		final int[][] smaller = new int[2][BUFFERS];
		final boolean[][] open = new boolean[2][BUFFERS];

		int run(int number, Step step, boolean[] skipped) {
			int seen = number;
			for (int i = 0; i < BUFFERS; i++) {
				int side = step.sides[i] ? 1 : 0;
				if (step.made[i] && !skipped[i]) {
					smaller[side][i] = Objects.hash(full[side][i]);
					open[side][i] = true;
				}
			}
			for (int i = 0; i < BUFFERS; i++) {
				int side = step.sides[i] ? 1 : 0;
				seen = Objects.hash(seen, full[side][i]);
				if (step.looks[i] == Look.ANY || step.looks[i] == Look.FILTERED && open[side][i]) {
					seen = Objects.hash(seen, smaller[side][i]);
				}
			}
			full[step.sides[step.drawn] ? 0 : 1][step.drawn] = seen;
			return seen;
		}

		void end() {
			for (var side : open) {
				Arrays.fill(side, false);
			}
		}
	}

	/** Without the smaller sizes that nobody needs, every program sees the same as with all of them. */
	@Test
	void nobodySeesWhatIsLeftOut() {
		var random = new Random(118);
		int leftOut = 0;
		for (int round = 0; round < 20_000; round++) {
			var smaller = new UnusedMipmaps(BUFFERS);
			var steps = new ArrayList<Step>();
			var made = new ArrayList<UnusedMipmaps.Made[]>();
			var sides = new boolean[BUFFERS];
			for (int i = random.nextInt(1, 7); i > 0; i--) {
				var step = new Step(new boolean[BUFFERS], new Look[BUFFERS], sides.clone(), random.nextInt(BUFFERS));
				var mine = new UnusedMipmaps.Made[BUFFERS];
				for (int buffer = 0; buffer < BUFFERS; buffer++) {
					step.made[buffer] = random.nextInt(3) == 0;
					step.looks[buffer] = random.nextInt(25) == 0 ? Look.ANY : random.nextInt(4) == 0 ? Look.FILTERED : Look.NONE;
					mine[buffer] = step.made[buffer] ? smaller.make(buffer, sides[buffer]) : null;
				}
				for (int buffer = 0; buffer < BUFFERS; buffer++) {
					smaller.read(buffer, sides[buffer], step.looks[buffer]);
				}
				sides[step.drawn] ^= true;
				steps.add(step);
				made.add(mine);
			}
			var all = new Textures();
			var few = new Textures();
			for (int picture = 0; picture < 4; picture++) {
				for (int i = 0; i < steps.size(); i++) {
					var skipped = new boolean[BUFFERS];
					for (int buffer = 0; buffer < BUFFERS; buffer++) {
						var one = made.get(i)[buffer];
						skipped[buffer] = one != null && !one.isNeeded();
						leftOut += skipped[buffer] ? 1 : 0;
					}
					assertEquals(all.run(i, steps.get(i), new boolean[BUFFERS]), few.run(i, steps.get(i), skipped));
				}
				all.end();
				few.end();
			}
		}
		assertTrue(leftOut > 10_000, () -> "Only few were left out");
	}

	@Test
	void theSourceTellsHowFarAProgramLooks() {
		assertEquals(Look.NONE, look("vec4 c = texelFetch(colortex0, ivec2(gl_FragCoord.xy), 0);"));
		assertEquals(Look.NONE, look("vec4 c = texelFetch( colortex0 , ivec2(a[i], max(b, 1)) , 0 ) + textureLod(colortex0, uv, 0.0);"));
		assertEquals(Look.NONE, look("ivec2 s = textureSize(colortex0, 3); vec4 g = textureGather(colortex0, uv, 1);"));
		assertEquals(Look.NONE, look(""));
		assertEquals(Look.FILTERED, look("vec4 c = texture(colortex0, uv);"));
		assertEquals(Look.FILTERED, look("vec4 c = texelFetch(colortex0, at, 0) + textureLod(colortex0, uv, lod);"));
		assertEquals(Look.FILTERED, look("vec4 c = textureLod(colortex0, uv, 0.5);"));
		assertEquals(Look.ANY, look("vec4 c = texelFetch(colortex0, at, 2);"));
		assertEquals(Look.ANY, look("vec4 c = texelFetch(colortex0, at, level);"));
		assertEquals(Look.ANY, look("vec4 c = blur(colortex0, uv, 0);"));
		assertEquals(Look.ANY, look("vec4 c = blur(uv, colortex0);"));
		assertEquals(Look.ANY, look("vec4 c = texelFetch(colortex0, at"));
	}

	@Test
	void otherNamesDoNotCount() {
		assertEquals(Look.NONE,
				UnusedMipmaps.look("uniform sampler2D colortex10;\nvoid main() { c = texture(colortex10, uv); }", "colortex1"));
	}

	private static Look look(String code) {
		return List.of("uniform sampler2D colortex0;\n", "layout(binding = 3) uniform highp sampler2D colortex0;\n").stream()
				.map(declaration -> UnusedMipmaps.look("#version 330 core\n" + declaration + "void main() { " + code + " }", "colortex0"))
				.reduce((a, b) -> {
					assertEquals(a, b);
					return a;
				}).orElseThrow();
	}
}
