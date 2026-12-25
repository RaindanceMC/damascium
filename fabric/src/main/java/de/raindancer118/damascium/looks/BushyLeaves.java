package de.raindancer118.damascium.looks;

import java.util.function.Function;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Leaves get two crossed sheets that reach beyond the block, with the same leaves on them and a ragged edge. */
record BushyLeaves(Function<TextureAtlasSprite, TextureAtlasSprite> ragged) implements Dress {
	static final int VARIANTS = 6;
	/** From the middle to the end of a sheet, in blocks. */
	private static final float REACH = 1.2F;
	/** In degrees, how far each variant is turned and leans over. Along the sides, a sheet would be a thin line in front of the block. */
	private static final float[] TURNS = {35, 48, 58, 41, 54, 30};
	private static final float[] LEANS = {14, -11, 18, -16, 9, -20};

	@Override
	public boolean change(Quads quads, int variant) {
		var side = quads.at(Direction.NORTH);
		if (side.isEmpty() || !quads.at(null).isEmpty()) {
			// The resource pack has made something of its own
			return false;
		}
		var leaves = side.getFirst();
		var texture = ragged.apply(leaves.getSprite());
		if (texture == null) {
			return false;
		}
		for (int sheet = 0; sheet < 2; sheet++) {
			var turn = new Quaternionf().rotateY((float) Math.toRadians(TURNS[variant] + 90 * sheet))
					.rotateX((float) Math.toRadians(sheet == 0 ? LEANS[variant] : -LEANS[(variant + 1) % VARIANTS]));
			quads.at(null)
					.addAll(Cards.bothSides(square(turn), Cards.Patch.all(texture), leaves.getTintIndex(), Direction.UP, leaves.isShade()));
		}
		return true;
	}

	private static Vector3f[] square(Quaternionf turn) {
		var corners = new Vector3f[] {new Vector3f(-REACH, REACH, 0), new Vector3f(-REACH, -REACH, 0), new Vector3f(REACH, -REACH, 0),
			new Vector3f(REACH, REACH, 0)};
		for (var corner : corners) {
			turn.transform(corner).add(0.5F, 0.5F, 0.5F);
		}
		return corners;
	}
}
