package de.raindancer118.damascium.looks;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;
import org.joml.Quaternionf;
import org.joml.Vector2f;
import org.joml.Vector3f;

/**
 * Carrots, potatoes, beetroots and nether wart as plants of their own that have a body, made of nothing but their texture. The leaves above
 * a body in the picture become a tuft on it. What has no roots to be seen is only full. All lengths are in texels.
 */
final class SolidCrops {
	/** Texels of a block in Minecraft's own textures. */
	private static final float USUAL = 16;
	/** Where the plants stand, the one in the middle last. */
	private static final float[][] SPOTS = {{4, 4}, {12, 4}, {12, 12}, {4, 12}, {8, 8}};
	/** What makes them look less orderly: how far each is moved, turned in degrees, and sunk into the ground. */
	private static final float[][] ASIDE = {{0.2F, -0.3F}, {-0.4F, 0.3F}, {0.3F, -0.1F}, {-0.2F, 0.4F}, {0.1F, 0.2F}};
	private static final float[] TURNS = {12, -20, 27, -9, 41};
	private static final float[] DEPTHS = {0, 0.4F, 0.15F, 0.5F, 0.3F};
	/** Roots are larger than in the picture, or their leaves would hide them. */
	private static final float ROOT_WIDTH = 1.15F;
	private static final float ROOT_HEIGHT = 1.6F;
	private static final float HIGHEST_ROOT = 4;
	/** Of all bodies, so there is some space between them. */
	private static final float WIDEST = 6;
	/** Width of a tuft. */
	private static final int LEAVES = 5;
	/** From the middle of a body to its leaves, and how much farther they are per texel of their height. */
	private static final float OUT = 0.8F;
	private static final float LEAN = 0.24F;

	private final List<BakedQuad> leaves = new ArrayList<>();
	private final List<BakedQuad> roots = new ArrayList<>();
	private final BakedQuad like;
	private final Texels texels;
	private final int rootRows;
	/** How many blocks the whole texture is high. Some resource packs have plants of two. */
	private final float blocks;

	private SolidCrops(BakedQuad like, Texels texels) {
		this.like = like;
		this.texels = texels;
		rootRows = texels.rootRows();
		blocks = Cards.textureHeight(like);
	}

	/** Bodies come last and are shaded, unlike everything else of a plant. */
	static boolean change(Dress.Quads quads, int variant) {
		var old = quads.at(null);
		if (!FullPlants.isField(old)) {
			return false;
		}
		var like = old.getFirst();
		var texels = Texels.of(like.getSprite());
		if (texels == null || texels.rootRows() == 0) {
			return FullPlants.crops(quads, variant);
		}
		old.clear();
		old.addAll(plant(like, texels, variant));
		return true;
	}

	/** @param like one of the quads that the plant usually has */
	static List<BakedQuad> plant(BakedQuad like, Texels texels, int variant) {
		var crops = new SolidCrops(like, texels);
		var bodies = new ArrayList<>(Body.of(texels, crops.rootRows));
		bodies.sort(Comparator.comparing(Body::size).reversed());
		int middle = SPOTS.length - 1;
		for (int i = 0; i < middle; i++) {
			// Different ones side by side, and the smallest between them
			crops.add(bodies.get((i + variant) % Math.max(1, bodies.size() - 1)), i, variant);
		}
		crops.add(bodies.getLast(), middle, variant);
		var all = new ArrayList<>(crops.leaves);
		all.addAll(crops.roots);
		return all;
	}

	private void add(Body body, int spot, int variant) {
		float scale = texels.size / USUAL;
		boolean hasLeaves = rootRows < texels.size;
		int quarter = 90 * variant;
		var at = new Vector3f(SPOTS[spot][0] + ASIDE[spot][0] - USUAL / 2, -DEPTHS[spot], SPOTS[spot][1] + ASIDE[spot][1] - USUAL / 2)
				.rotateY((float) Math.toRadians(quarter)).add(USUAL / 2, 0, USUAL / 2).mul(scale)
				.add(0, Cards.lowest(like) * texels.size, 0);
		float turn = quarter + TURNS[spot];
		float height = hasLeaves ? Math.min(ROOT_HEIGHT * blocks, HIGHEST_ROOT * scale / rootRows) : blocks;
		var size = new Vector2f(Math.min((hasLeaves ? ROOT_WIDTH : 1) * blocks, WIDEST * scale / body.width()), height);
		body.add(roots, texels, like, at, new Quaternionf().rotateY((float) Math.toRadians(turn)), size);
		if (hasLeaves) {
			tuft(body, at.add(0, rootRows * height, 0), turn);
		}
	}

	/** @param at the upper end of the body */
	private void tuft(Body body, Vector3f at, float turn) {
		float scale = texels.size / USUAL;
		float half = LEAVES * scale / 2 / blocks;
		int left = Math.max(0, Math.round(body.middle() - half));
		int right = Math.min(texels.size, Math.round(body.middle() + half));
		float from = (left - body.middle()) * blocks;
		float to = (right - body.middle()) * blocks;
		float size = texels.size;
		var patch = new Cards.Patch(like.getSprite(), left / size, 0, right / size, 1 - rootRows / size);
		float height = (size - rootRows) * blocks;
		for (int side = 0; side < 4; side++) {
			var around = new Quaternionf().rotateY((float) Math.toRadians(turn + 90 * side));
			float out = OUT * scale;
			float outAtTop = out + LEAN * height;
			var corners = new Vector3f[] {new Vector3f(from, height, outAtTop), new Vector3f(from, 0, out), new Vector3f(to, 0, out),
				new Vector3f(to, height, outAtTop)};
			for (var corner : corners) {
				around.transform(corner).add(at).div(size);
			}
			leaves.addAll(Cards.bothSides(corners, patch, like.getTintIndex(), Direction.UP, false));
		}
	}
}
