package de.raindancer118.damascium.looks;

import java.util.ArrayList;
import java.util.function.Function;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import org.joml.Vector3f;

/** Wool gets hair: every side shows up twice more just above itself, each time with more gaps. */
record Fur(Function<TextureAtlasSprite, TextureAtlasSprite> hair) implements Dress {
	/** In blocks above the wool. The dense layer is in the left half of the texture. */
	private static final float[] LAYERS = {0.6F / 16, 1.2F / 16};

	@Override
	public boolean change(Quads quads, int variant) {
		boolean any = grow(quads, null);
		for (var side : Direction.values()) {
			any |= grow(quads, side);
		}
		return any;
	}

	private boolean grow(Quads quads, Direction side) {
		var hairs = new ArrayList<BakedQuad>();
		for (var wool : quads.at(side)) {
			var texture = hair.apply(wool.getSprite());
			if (texture == null || wool.getDirection() == Direction.DOWN && side == null) {
				continue;
			}
			var out = new Vector3f(wool.getDirection().step());
			for (int i = 0; i < LAYERS.length; i++) {
				float far = LAYERS[i];
				var patch = new Cards.Patch(texture, i / 2F, 0, (i + 1) / 2F, 1);
				hairs.add(Cards.painted(Cards.moved(wool, corner -> corner.fma(far, out)), patch));
			}
		}
		quads.at(side).addAll(hairs);
		return !hairs.isEmpty();
	}
}
