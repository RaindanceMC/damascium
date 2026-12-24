package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.platform.NativeImage;
import de.raindancer118.damascium.mixin.SpriteContentsAccessor;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/** Remembers how transparent textures get in any of their frames. */
public final class SpriteOpacity {
	/** Blocks with holes leave out what is below. A texture that never gets there cannot open or close one. */
	private static final int HOLE = 128;

	/** Kept in the texture itself: every worker asks for every quad. */
	public interface Known {
		/** @return least alpha, or -1 if nobody looked yet */
		int damascium$leastAlpha();

		void damascium$leastAlpha(int alpha);
	}

	private SpriteOpacity() {
	}

	static boolean isOpaque(TextureAtlasSprite sprite) {
		return least(sprite.contents()) == 255;
	}

	public static boolean hasHoles(SpriteContents contents) {
		return least(contents) < HOLE;
	}

	private static int least(SpriteContents contents) {
		var known = (Known) contents;
		int least = known.damascium$leastAlpha();
		if (least < 0) {
			least = scan(((SpriteContentsAccessor) contents).damascium$image());
			known.damascium$leastAlpha(least);
		}
		return least;
	}

	private static int scan(NativeImage image) {
		if (image.format() != NativeImage.Format.RGBA) {
			return 0;
		}
		int least = 255;
		for (int y = 0; y < image.getHeight(); y++) {
			for (int x = 0; x < image.getWidth(); x++) {
				least = Math.min(least, image.getPixelRGBA(x, y) >>> 24);
			}
		}
		return least;
	}
}
