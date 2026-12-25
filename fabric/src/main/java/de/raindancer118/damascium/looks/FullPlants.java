package de.raindancer118.damascium.looks;

import java.util.List;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Crops that fill their field, and petals that lie on top of each other instead of side by side. */
final class FullPlants {
	static final int VARIANTS = 6;
	/** Crops stand on farmland, which is a little lower than a block. */
	private static final float GROUND = -1 / 16F;
	/** Of Minecraft's own plants, in blocks. */
	private static final float LARGEST = 1.01F;
	private static final int ROWS = 4;
	private static final int CROSSED = 2;
	/** From the middle of the block to a row, and how much farther out it is at the top. */
	private static final float ROW = 4.5F / 16;
	private static final float LEAN = 2.5F / 16;
	/** Half the width of a crossed sheet. Its texture keeps its size. */
	private static final float HALF = 0.5F;
	/** In degrees. */
	private static final float[] TURNS = {0, 9, -7, 4, -11, 6};
	private static final float[] HEIGHTS = {1, 1.08F, 0.94F, 1.12F, 0.98F, 1.04F};
	/** What lies on the petals: how much it is turned, in degrees, how large it is, how far above and aside, and how much it leans over. */
	private static final float[][] LAYERS = {{75, 0.9F, 0.8F / 16, 3 / 16F, 9}, {200, 0.78F, 1.7F / 16, 3.2F / 16, 14}};

	private FullPlants() {}

	/** Those that a resource pack has already spread out, or drawn larger than a block, stay as they are. */
	static boolean crops(Dress.Quads quads, int variant) {
		var old = quads.at(null);
		if (!isField(old) || !old.stream().allMatch(Cards::isUpright) || Cards.textureHeight(old.getFirst()) > LARGEST) {
			return false;
		}
		var like = old.getFirst();
		old.clear();
		var patch = Cards.Patch.all(like.getSprite());
		float height = HEIGHTS[variant];
		for (int i = 0; i < ROWS; i++) {
			float lean = LEAN * (0.6F + 0.2F * ((variant + i) % ROWS));
			old.addAll(sheet(patch, like, TURNS[variant] + 90 * i, ROW, lean, height * HEIGHTS[(variant + i) % VARIANTS]));
		}
		for (int i = 0; i < CROSSED; i++) {
			old.addAll(sheet(patch, like, TURNS[variant] + 45 + 90 * i, 0, 0, height));
		}
		return true;
	}

	/** @return whether all quads show the same picture from the ground up */
	static boolean isField(List<BakedQuad> quads) {
		return !quads.isEmpty() && quads.stream().allMatch(quad -> isPicture(quad, quads.getFirst()));
	}

	private static boolean isPicture(BakedQuad quad, BakedQuad first) {
		return quad.getSprite() == first.getSprite() && quad.getTintIndex() == first.getTintIndex() && !quad.isShade()
				&& Cards.highest(quad) - Cards.lowest(quad) > 0.9F;
	}

	/**
	 * @param turn around the middle of the block, in degrees
	 * @param out how far from there
	 * @param lean how much farther the top is
	 */
	private static List<BakedQuad> sheet(Cards.Patch patch, BakedQuad like, float turn, float out, float lean, float height) {
		var around = new Quaternionf().rotateY((float) Math.toRadians(turn));
		float top = GROUND + height;
		var corners = new Vector3f[] {new Vector3f(-HALF, top, out + lean), new Vector3f(-HALF, GROUND, out),
			new Vector3f(HALF, GROUND, out),
			new Vector3f(HALF, top, out + lean)};
		for (var corner : corners) {
			around.transform(corner).add(0.5F, 0, 0.5F);
		}
		return Cards.bothSides(corners, patch, like.getTintIndex(), Direction.UP, false);
	}

	static boolean petals(Dress.Quads quads, int variant) {
		var free = quads.at(null);
		var flat = free.stream().filter(Cards::isFlat).toList();
		for (int i = 0; i < flat.size(); i++) {
			var petals = flat.get(i);
			for (int layer = 0; layer < LAYERS.length; layer++) {
				// Both sides of the same petals have to go the same way
				free.add(raised(petals, LAYERS[layer], 50 * variant + 160 * layer));
			}
		}
		return !flat.isEmpty();
	}

	private static BakedQuad raised(BakedQuad petals, float[] layer, float direction) {
		var middle = Cards.middle(petals);
		double angle = Math.toRadians(direction);
		var turn = new Quaternionf().rotateAxis((float) Math.toRadians(layer[4]), (float) Math.cos(angle), 0, (float) Math.sin(angle))
				.rotateY((float) Math.toRadians(layer[0]));
		return Cards.moved(petals, corner -> turn.transform(corner.sub(middle).mul(layer[1])).add(middle)
				.add((float) Math.sin(angle) * layer[3], layer[2], (float) Math.cos(angle) * layer[3]));
	}
}
