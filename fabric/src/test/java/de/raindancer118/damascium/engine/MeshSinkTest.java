package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.Arrays;
import java.util.Random;
import java.util.stream.IntStream;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import sun.misc.Unsafe;

class MeshSinkTest {
	private static final float[] SHADE = {1, 0.8F, 0.6F, 0.2F};
	private static final int[] LIGHT = {0xF00000, 0xE00010, 0x700070, 0x0000F0};

	/** Stands in for what mixins add in the game. */
	private static final class Texture extends SpriteContents implements SpriteOpacity.Known {
		private Texture() {
			super(null, null, null, null);
		}

		@Override
		public int damascium$leastAlpha() {
			return 255;
		}

		@Override
		public void damascium$leastAlpha(int alpha) {}
	}

	private static final class Sprite extends TextureAtlasSprite {
		private Sprite() {
			super(null, null, 0, 0, 0, 0);
		}

		@Override
		public SpriteContents contents() {
			return bare(Texture.class);
		}
	}

	private static final class Quad extends BakedQuad implements PackedQuad.Holder {
		private PackedQuad baked;

		private Quad(int[] corners) {
			super(corners, 0, Direction.UP, bare(Sprite.class), true);
		}

		@Override
		public PackedQuad damascium$baked() {
			return baked;
		}

		@Override
		public void damascium$baked(PackedQuad baked) {
			this.baked = baked;
		}
	}

	static <T> T bare(Class<T> type) {
		try {
			var field = Unsafe.class.getDeclaredField("theUnsafe");
			field.setAccessible(true);
			return type.cast(((Unsafe) field.get(null)).allocateInstance(type));
		} catch (ReflectiveOperationException failure) {
			throw new AssertionError(failure);
		}
	}

	private static PackedQuad top() {
		return top(1);
	}

	/** @param width how far it goes along x, starting at the block */
	private static PackedQuad top(float width) {
		int[] corners = new int[32];
		for (int i = 0; i < 4; i++) {
			corners[8 * i] = Float.floatToRawIntBits((i >> 1) * width);
			corners[8 * i + 1] = Float.floatToRawIntBits(1);
			corners[8 * i + 2] = Float.floatToRawIntBits((i + 1 >> 1) & 1);
			corners[8 * i + 3] = 0xFFC08040;
			corners[8 * i + 4] = Float.floatToRawIntBits(i / 8F);
			corners[8 * i + 5] = Float.floatToRawIntBits(i / 16F);
		}
		return PackedQuad.of(new Quad(corners));
	}

	private static int[] stored(MeshStyle style, boolean beside) {
		var sink = new MeshSink();
		sink.start(style);
		sink.begin(Layer.SOLID);
		sink.tint(0x60A040);
		sink.brightness = 0.5F;
		if (beside) {
			sink.quad(top(), 3F, 4F, 5F, SHADE, LIGHT);
		} else {
			sink.quad(top(), 3, 4, 5, SHADE, LIGHT);
		}
		var mesh = new Mesh();
		sink.finish(mesh, 0, 0, 0);
		int[] quads = new int[mesh.total * Quads.INTS];
		mesh.quads.asIntBuffer().get(quads);
		mesh.free();
		return quads;
	}

	/** Plants stand a bit beside the grid and take another way. */
	@ParameterizedTest
	@CsvSource({"false, 1", "true, 1", "true, 0.7"})
	void quadsBesideTheGridLookLikeThoseInIt(boolean occlusionInAlpha, float occlusion) {
		var style = new MeshStyle(false, false, occlusionInAlpha, occlusion);
		assertArrayEquals(stored(style, false), stored(style, true));
	}

	/** Boxes are rounded up, there has to be room for that as well. */
	@ParameterizedTest
	@ValueSource(floats = {1, 8.9F, 8.9687F, 8.96875F, 8.97F, 8.9999F, 9})
	void whatCanBeMovedKeepsItsBox(float width) {
		var quad = top(width);
		assertEquals(width < 8.96875F, quad.movable);
		if (quad.movable) {
			int[] corners = quad.corners.clone();
			for (int i = 0; i < Quads.INTS; i += Quads.CORNER_INTS) {
				corners[i] += 15 << 11 | 15 << 27;
				corners[i + 1] += 15 << 11;
			}
			assertEquals(Quads.high(corners, 0), quad.high + (15 << 5 | 15 << 15 | 15 << 25));
		}
	}

	/** The shader looks for {@link QuadPairs} in everything that can have holes. */
	@ParameterizedTest
	@ValueSource(ints = {Layer.MIPPED, Layer.CUTOUT, Layer.TRANSLUCENT})
	void nothingInvisibleLooksLikeAPair(int layer) {
		for (int[] plane : new int[][] {{0, 1, 0, 0, 0, 1}, {1, 0, 0, 0, 0, 1}, {1, 0, 0, 0, 1, 0}, {1, 0, 1, 0, 1, 0}}) {
			var sink = new MeshSink();
			sink.start(MeshStyle.MINECRAFT);
			sink.begin(layer);
			for (int i = 0; i < 4; i++) {
				int one = i >> 1;
				int two = i + 1 >> 1 & 1;
				sink.addVertex(one * plane[0] + two * plane[3], one * plane[1] + two * plane[4], one * plane[2] + two * plane[5])
						.setColor(10, 20, 30, 0).setUv(0, 0).setLight(0);
			}
			var mesh = new Mesh();
			sink.finish(mesh, 0, 0, 0);
			int[] quads = new int[mesh.total * Quads.INTS];
			mesh.quads.asIntBuffer().get(quads);
			mesh.free();
			for (int at = 0; at < quads.length; at += Quads.INTS) {
				assertFalse(QuadPairs.isPair(quads, at), () -> Arrays.toString(plane));
			}
		}
	}

	/** Only blended things may have less than full alpha without anybody asking. See docs/PROOF.md, lemma 39. */
	@Test
	void tellsWhenAlphaMatters() {
		var sink = new MeshSink();
		sink.start(MeshStyle.MINECRAFT);
		for (int layer = 0; layer < Layer.COUNT; layer++) {
			for (int alpha : new int[] {255, 254, 0, 255}) {
				for (int corner = 0; corner < 4; corner++) {
					sink.begin(layer);
					for (int i = 0; i < 4; i++) {
						sink.addVertex(i >> 1, 1, i + 1 >> 1 & 1).setColor(10, 20, 30, i == corner ? alpha : 255).setUv(0, 0).setLight(0);
					}
					var mesh = new Mesh();
					sink.finish(mesh, 0, 0, 0);
					mesh.free();
					assertEquals(layer != Layer.TRANSLUCENT && alpha != 255, mesh.sheer);
				}
			}
			sink.begin(layer);
			sink.quad(top(), 3, 4, 5, SHADE, LIGHT);
			sink.quad(top(), 3F, 4F, 5F, SHADE, LIGHT);
			var mesh = new Mesh();
			sink.finish(mesh, 0, 0, 0);
			mesh.free();
			assertFalse(mesh.sheer);
		}
	}

	/** Models of other mods come in single corners. Grass would move in the wind with the plant after it. */
	@Test
	void theLastQuadOfABlockKeepsItsMark() {
		var sink = new MeshSink();
		sink.start(new MeshStyle(true, false, false, 1));
		sink.begin(Layer.SOLID);
		for (int block = 1; block <= 3; block++) {
			sink.mark(block);
			for (int i = 0; i < 4; i++) {
				sink.addVertex(block + (i >> 1), 1, i + 1 >> 1 & 1).setColor(10, 20, 30, 255).setUv(0, 0).setLight(0);
			}
		}
		var mesh = new Mesh();
		sink.finish(mesh, 0, 0, 0);
		int[] quads = new int[mesh.total * Quads.INTS];
		mesh.quads.asIntBuffer().get(quads);
		int[] marks = new int[mesh.total];
		mesh.marks.asIntBuffer().get(marks);
		mesh.free();
		for (int i = 0; i < marks.length; i++) {
			int at = i * Quads.INTS;
			int least = Integer.MAX_VALUE;
			for (int corner = 0; corner < Quads.INTS; corner += Quads.CORNER_INTS) {
				least = Math.min(least, quads[at + corner] & 0xFFFF);
			}
			assertEquals(least - Quads.position(0F) >> 11, marks[i]);
		}
	}

	@Test
	void copiesLookLikeDrawnThere() {
		var random = new Random(118);
		for (int i = 0; i < 1000; i++) {
			float[] corners = new float[4 * 12];
			for (int c = 0; c < corners.length; c++) {
				corners[c] = random.nextInt(17) / 16F;
			}
			int layer = random.nextInt(Layer.COUNT);
			var sink = new MeshSink();
			sink.start(MeshStyle.MINECRAFT);
			sink.begin(layer);
			sink.record(true);
			draw(sink, corners, 9, 14, 3);
			int[] recorded = sink.recorded(9, 14, 3);
			var first = new Mesh();
			sink.finish(first, 0, 0, 0);
			first.free();
			int x = random.nextInt(16);
			int y = random.nextInt(16);
			int z = random.nextInt(16);
			sink.begin(layer);
			sink.copies(recorded, x, y, z);
			var copied = new Mesh();
			sink.finish(copied, 0, 0, 0);
			sink.begin(layer);
			draw(sink, corners, x, y, z);
			var drawn = new Mesh();
			sink.finish(drawn, 0, 0, 0);
			assertEquals(4, IntStream.of(drawn.counts).sum());
			assertEquals(drawn.quads, copied.quads);
			assertEquals(drawn.boxes, copied.boxes);
			assertArrayEquals(drawn.counts, copied.counts);
			assertEquals(drawn.leaks, copied.leaks);
			drawn.free();
			copied.free();
		}
	}

	private static void draw(MeshSink sink, float[] corners, int x, int y, int z) {
		for (int c = 0; c < corners.length; c += 3) {
			sink.addVertex(x + corners[c], y + corners[c + 1], z + corners[c + 2]).setColor(c, 2 * c, 255 - c, 255).setUv(c / 64F, c / 128F)
					.setLight(0xF000A0).setNormal(0, 1, 0);
		}
	}
}
