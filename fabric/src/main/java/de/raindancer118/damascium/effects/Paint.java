package de.raindancer118.damascium.effects;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.LoggerFactory;

/** The colors that blocks have, from their own textures. Red is in the lowest byte, like in the pictures of the game. */
final class Paint {
	/** So many for each texture, from dark to bright. */
	static final int SHADES = 16;
	private static final ResourceLocation RAIN = ResourceLocation.withDefaultNamespace("textures/environment/rain.png");
	private static final int[] WHITE = {0xFFFFFF};
	/** That of white, see {@link #brightness}. */
	private static final int BRIGHTEST = 10 * 255;

	private static final Map<TextureAtlasSprite, int[]> KNOWN = new IdentityHashMap<>();
	/** A new one comes with every other set of resource packs. */
	private static BakedModel resources;
	/** Or 0 if nobody has looked yet. */
	private static int rain;

	private Paint() {}

	static TextureAtlasSprite sprite(BlockState state) {
		return Minecraft.getInstance().getModelManager().getBlockModelShaper().getParticleIcon(state);
	}

	private static void forgetOld() {
		var now = Minecraft.getInstance().getModelManager().getMissingModel();
		if (now != resources) {
			resources = now;
			KNOWN.clear();
			rain = 0;
		}
	}

	/** @return colors of the texture from dark to bright, without the tint of the biome */
	static int[] shades(TextureAtlasSprite sprite) {
		forgetOld();
		var shades = KNOWN.get(sprite);
		if (shades == null) {
			var image = sprite.contents().byMipLevel[0];
			shades = pick(image, sprite.contents().width(), sprite.contents().height(), SHADES);
			KNOWN.put(sprite, shades);
		}
		return shades;
	}

	/** @return the color that is farthest from gray, like that of the pieces in an ore */
	static int brightest(TextureAtlasSprite sprite) {
		int best = 0;
		int most = -1;
		for (int color : shades(sprite)) {
			int red = color & 255;
			int green = color >> 8 & 255;
			int blue = color >> 16 & 255;
			int high = Math.max(red, Math.max(green, blue));
			int strength = 2 * (high - Math.min(red, Math.min(green, blue))) + high;
			if (strength > most) {
				most = strength;
				best = color;
			}
		}
		return best;
	}

	/** @return as many colors as wanted that are spread over all visible pixels, from dark to bright */
	static int[] pick(NativeImage image, int width, int height, int count) {
		var pixels = new int[width * height];
		int visible = 0;
		for (int i = 0; i < pixels.length; i++) {
			int color = image.getPixelRGBA(i % width, i / width);
			if (color >>> 24 > 127) {
				pixels[visible++] = color & 0xFFFFFF;
			}
		}
		return pick(pixels, visible, count);
	}

	static int[] pick(int[] pixels, int visible, int count) {
		if (visible == 0) {
			return WHITE;
		}
		var sorted = sorted(pixels, visible);
		var picked = new int[count];
		for (int i = 0; i < count; i++) {
			picked[i] = sorted[(int) ((i + 0.5) * visible / count)];
		}
		return picked;
	}

	/** Counts how many there are of each brightness, because the skin of a mob may have a million pixels and somebody waits. */
	private static int[] sorted(int[] pixels, int visible) {
		var places = new int[BRIGHTEST + 2];
		for (int i = 0; i < visible; i++) {
			places[brightness(pixels[i]) + 1]++;
		}
		for (int i = 1; i < places.length; i++) {
			places[i] += places[i - 1];
		}
		var sorted = new int[visible];
		for (int i = 0; i < visible; i++) {
			sorted[places[brightness(pixels[i])]++] = pixels[i];
		}
		return sorted;
	}

	static int brightness(int color) {
		return 3 * (color & 255) + 6 * (color >> 8 & 255) + (color >> 16 & 255);
	}

	/** @return the color of water there */
	static int water(BlockAndTintGetter level, BlockPos pos) {
		return turned(BiomeColors.getAverageWaterColor(level, pos));
	}

	/** @return the color of the rain, which resource packs may change */
	static int rain() {
		forgetOld();
		if (rain == 0) {
			rain = WHITE[0];
			var file = Minecraft.getInstance().getResourceManager().getResource(RAIN);
			if (file.isPresent()) {
				try (var stream = file.get().open(); var image = NativeImage.read(stream)) {
					rain = mix(pick(image, image.getWidth(), image.getHeight(), SHADES)[SHADES * 3 / 4], WHITE[0], 0.25F);
				} catch (IOException broken) {
					LoggerFactory.getLogger("Damascium").warn("Cannot read {}", RAIN, broken);
				}
			}
		}
		return rain;
	}

	/** Between red in the lowest byte and blue in it. */
	private static int turned(int color) {
		return (color & 255) << 16 | color & 0xFF00 | color >> 16 & 255;
	}

	/** @return the tint of the biome with red in the lowest byte, white if there is none */
	static int tint(BlockState state, BlockAndTintGetter level, BlockPos pos) {
		int tint = Minecraft.getInstance().getBlockColors().getColor(state, level, pos, 0);
		return tint == -1 ? WHITE[0] : turned(tint);
	}

	static int multiply(int a, int b) {
		return (a & 255) * (b & 255) / 255 | (a >> 8 & 255) * (b >> 8 & 255) / 255 << 8 | (a >> 16 & 255) * (b >> 16 & 255) / 255 << 16;
	}

	/** @param share how much of the second one is in it */
	static int mix(int a, int b, float share) {
		return mix(a, b, share, 0) | mix(a, b, share, 8) | mix(a, b, share, 16);
	}

	private static int mix(int a, int b, float share, int shift) {
		int from = a >> shift & 255;
		return (int) (from + ((b >> shift & 255) - from) * share + 0.5F) << shift;
	}
}
