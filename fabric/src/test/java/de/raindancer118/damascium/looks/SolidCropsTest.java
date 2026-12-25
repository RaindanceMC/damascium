package de.raindancer118.damascium.looks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;
import org.joml.Quaternionf;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class SolidCropsTest {
	private static final int SIZE = 16;
	private static final int GREEN = 0xFF20A030;
	private static final int ORANGE = 0xFF1080E0;
	private static final int YELLOW = 0xFF65BBDC;
	private static final Texels CARROTS = picture(" oooooooooooo", "  oo  oo  oo", "  gg  g   gg", "  gggggggggg", "  g   g   g");
	private static final Texels WARTS = picture("  oo   oo  oo", "  oo  oooo oo", "  oo   oo  oo", "oooooo    oooo", "oooooo", " oooo");
	private static final Texels STALKS = picture("g  g  g", "g  gg g", "gg g  o", "ooooooo", "o  o  o");

	private final BakedQuad like = Cards.moved(Sprites.upright(Sprites.sprite("crop"), 1), corner -> corner.sub(0, 1F / SIZE, 0));

	/** @param rows from the ground up, with g for leaves, o for roots and y for ripe wheat */
	private static Texels picture(String... rows) {
		int[] colors = new int[SIZE * SIZE];
		for (int y = 0; y < rows.length; y++) {
			for (int x = 0; x < rows[y].length(); x++) {
				char kind = rows[y].charAt(x);
				colors[(SIZE - 1 - y) * SIZE + x] = kind == 'g' ? GREEN : kind == 'o' ? ORANGE : kind == 'y' ? YELLOW : 0;
			}
		}
		return Texels.of(SIZE, colors);
	}

	private record Ray(Vector3f from, Vector3f along) {
		/** From somewhere around the block to somewhere in it. */
		static Ray random(Random random) {
			var at = new Vector3f(random.nextFloat(), random.nextFloat(), random.nextFloat());
			double angle = 2 * Math.PI * random.nextDouble();
			float up = 2 * random.nextFloat() - 1;
			float flat = (float) Math.sqrt(1 - up * up);
			var along = new Vector3f(flat * (float) Math.cos(angle), up, flat * (float) Math.sin(angle));
			return new Ray(at.fma(-4, along), along);
		}

		/** @return how far it is to a box, or infinity */
		float to(Vector3f least, Vector3f most) {
			float in = 0;
			float out = Float.POSITIVE_INFINITY;
			for (int axis = 0; axis < 3; axis++) {
				float a = (least.get(axis) - from.get(axis)) / along.get(axis);
				float b = (most.get(axis) - from.get(axis)) / along.get(axis);
				in = Math.max(in, Math.min(a, b));
				out = Math.min(out, Math.max(a, b));
			}
			return in < out ? in : Float.POSITIVE_INFINITY;
		}

		/** @return how far it is to the first texel on the front of a quad, or infinity */
		float to(List<BakedQuad> quads, Texels texels) {
			float nearest = Float.POSITIVE_INFINITY;
			for (var quad : quads) {
				var normal = normal(quad);
				var corner = Cards.corner(quad, 1);
				float distance = new Vector3f(corner).sub(from).dot(normal) / along.dot(normal);
				if (along.dot(normal) >= 0 || distance >= nearest) {
					continue;
				}
				var hit = new Vector3f(from).fma(distance, along).sub(corner);
				var right = Cards.corner(quad, 2).sub(corner);
				var up = Cards.corner(quad, 0).sub(corner);
				float across = hit.dot(right) / right.lengthSquared();
				float high = hit.dot(up) / up.lengthSquared();
				if (across >= 0 && across <= 1 && high >= 0 && high <= 1 && shows(quad, across, high, texels)) {
					nearest = distance;
				}
			}
			return nearest;
		}

		private static Vector3f normal(BakedQuad quad) {
			var corner = Cards.corner(quad, 1);
			return Cards.corner(quad, 2).sub(corner).cross(Cards.corner(quad, 0).sub(corner)).normalize();
		}

		private static boolean shows(BakedQuad quad, float across, float high, Texels texels) {
			int[] data = quad.getVertices();
			var sprite = quad.getSprite();
			float u = mix(data[8 + 4], data[2 * 8 + 4], across);
			float v = mix(data[8 + 5], data[5], high);
			int x = (int) ((u - sprite.getU0()) / (sprite.getU1() - sprite.getU0()) * SIZE);
			int y = SIZE - 1 - (int) ((v - sprite.getV0()) / (sprite.getV1() - sprite.getV0()) * SIZE);
			return texels.isFilled(x, y);
		}

		private static float mix(int from, int to, float share) {
			return Float.intBitsToFloat(from) + share * (Float.intBitsToFloat(to) - Float.intBitsToFloat(from));
		}
	}

	/** Whatever is seen of a body, from wherever, is where a box would be that is filled. */
	@Test
	void aBodyIsAsDeepAsWide() {
		var random = new Random(6);
		for (var texels : List.of(CARROTS, WARTS)) {
			for (var body : Body.of(texels, texels.rootRows())) {
				var quads = new ArrayList<BakedQuad>();
				body.add(quads, texels, like, new Vector3f(8, 0, 8), new Quaternionf(), new Vector2f(1));
				for (int i = 0; i < 3000; i++) {
					var ray = Ray.random(random);
					float boxes = Float.POSITIVE_INFINITY;
					for (var box : body.boxes()) {
						float half = box.width() / 2F;
						boxes = Math.min(boxes, ray.to(new Vector3f(8 - half, box.bottom(), 8 - half).div(SIZE),
								new Vector3f(8 + half, box.top(), 8 + half).div(SIZE)));
					}
					same(ray, boxes, ray.to(quads, texels));
				}
			}
		}
	}

	private static void same(Ray ray, float expected, float seen) {
		// Nobody looks at crops from inside the field below them
		if (ray.along.y < 0 || expected == Float.POSITIVE_INFINITY || ray.from.y + expected * ray.along.y > 1E-4F) {
			assertEquals(expected, seen, 2E-3F, ray.toString());
		}
	}

	@Test
	void rootsAreWhatIsNotGreenAtTheGround() {
		assertEquals(2, CARROTS.rootRows());
		assertEquals(SIZE, WARTS.rootRows());
		assertEquals(0, STALKS.rootRows());
		assertEquals(0, picture().rootRows());
		assertEquals(0, picture("y  y", "yy y", "yyyy").rootRows());
	}

	@Test
	void everyRootBecomesABody() {
		var carrots = Body.of(CARROTS, 2);
		assertEquals(List.of(3F, 7F, 11F), carrots.stream().map(Body::middle).toList());
		assertEquals(List.of(new Body.Box(1, 0, 5, 1), new Body.Box(2, 1, 4, 2, 3)), carrots.getFirst().boxes());
		var warts = Body.of(WARTS, SIZE);
		assertEquals(3, warts.size());
		assertEquals(new Body.Box(1, 5, 5, 6, 5), warts.getFirst().boxes().getLast());
		assertEquals(new Body.Box(2, 0, 4, 3), warts.getFirst().boxes().getFirst());
	}

	@Test
	void plantsStandInTheirField() {
		var small = picture(" oooooo", " g oo g", " gggggg", " gggg");
		for (var texels : List.of(CARROTS, WARTS, small)) {
			for (int variant = 0; variant < FullPlants.VARIANTS; variant++) {
				var quads = SolidCrops.plant(like, texels, variant);
				assertTrue(quads.size() < 150, quads.size() + " quads");
				boolean isRoot = false;
				for (var quad : quads) {
					assertTrue(quad.isShade() || !isRoot, "roots have to be the last");
					isRoot |= quad.isShade();
					assertTrue(Cards.lowest(quad) > -1.6F / SIZE);
					assertTrue(Cards.highest(quad) < 1.1F);
					var middle = Cards.middle(quad);
					assertTrue(middle.x > 0 && middle.x < 1 && middle.z > 0 && middle.z < 1, "the wind asks where it is");
				}
				assertTrue(isRoot);
			}
		}
	}

	/** As with Minecraft's own shape, the texture covers two blocks then. */
	@Test
	void aPlantOfTwoBlocksStaysThatTall() {
		var tall = Cards.moved(like, corner -> corner.mul(1, 2, 1));
		assertEquals(2, Cards.textureHeight(tall), 1E-5F);
		var usual = SolidCrops.plant(like, CARROTS, 0);
		var twice = SolidCrops.plant(tall, CARROTS, 0);
		assertEquals(usual.size(), twice.size());
		for (int i = 0; i < usual.size(); i++) {
			float before = Cards.highest(usual.get(i)) - Cards.lowest(usual.get(i));
			float after = Cards.highest(twice.get(i)) - Cards.lowest(twice.get(i));
			// Roots do not grow beyond a quarter of a block
			assertTrue(usual.get(i).isShade() ? after < 0.3F : Math.abs(after - 2 * before) < 1E-4F, before + " and " + after);
		}
	}

	@Test
	void rootsNextToEachOtherAreDifferentIfThereAreAny() {
		var warts = Body.of(WARTS, SIZE);
		var tops = SolidCrops.plant(like, WARTS, 0).stream().filter(quad -> quad.getDirection() == Direction.UP).map(Cards::highest)
				.toList();
		for (var wart : warts) {
			float top = (wart.boxes().getLast().top() * Math.min(1, SolidCrops.WIDEST / wart.width()) - 1) / SIZE;
			assertTrue(tops.stream().anyMatch(height -> height <= top && height > top - 0.6F / SIZE), "a cap at " + wart);
		}
	}
}
