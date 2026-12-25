package de.raindancer118.damascium.looks;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.util.function.BiFunction;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.renderer.texture.atlas.SpriteSourceType;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceMetadata;
import net.minecraft.util.Mth;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Textures that are made of those of the resource packs: leaves with a ragged edge, and hair for wool. */
public final class LookSprites implements SpriteSource {
	private static final Logger LOG = LoggerFactory.getLogger("Damascium");
	private static final String FOLDER = "textures/block";
	private static final String RAGGED = "look/ragged/";
	private static final String HAIR = "look/hair/";
	/** Texels of a block in Minecraft's own textures. */
	private static final int USUAL = 16;
	/** Larger textures lose every second texel or more, because ours are several times as large. */
	private static final int LARGEST = 64;
	/** A ragged texture is this many blocks wide. */
	private static final int BLOCKS = 2;
	/** Twigs around the middle. Lengths are in blocks. */
	private static final int TWIGS = 9;
	private static final float CORE = 0.66F;
	private static final float FRAY = 0.06F;
	/** Of all texels of the two layers of hair. */
	private static final float[] DENSITY = {0.62F, 0.3F};
	/** Deep hair is darker. */
	private static final float[] BRIGHTNESS = {0.93F, 1.03F};

	@Override
	public void run(ResourceManager resources, Output output) {
		add(resources, output, "leaves.png", RAGGED, LookSprites::ragged);
		add(resources, output, "_wool.png", HAIR, LookSprites::hair);
	}

	/** Minecraft only asks for it to write the source into a file. */
	@Override
	public SpriteSourceType type() {
		throw new UnsupportedOperationException();
	}

	private static void add(ResourceManager resources, Output output, String ending, String folder,
			BiFunction<NativeImage, Integer, NativeImage> paint) {
		resources.listResources(FOLDER, file -> file.getPath().endsWith(ending)).forEach((file, resource) -> {
			var name = id(folder, TEXTURE_ID_CONVERTER.fileToId(file));
			output.add(name, loader -> paint(name, resource, paint));
		});
	}

	private static SpriteContents paint(ResourceLocation name, Resource resource, BiFunction<NativeImage, Integer, NativeImage> paint) {
		try (var in = resource.open(); var image = NativeImage.read(in)) {
			// Animated ones have their pictures below each other, the first one is enough
			int size = Math.min(image.getWidth(), image.getHeight());
			var painted = paint.apply(image, size);
			return new SpriteContents(name, new FrameSize(painted.getWidth(), painted.getHeight()), painted, ResourceMetadata.EMPTY);
		} catch (IOException | RuntimeException failure) {
			LOG.warn("Cannot make {} of a texture", name, failure);
			return null;
		}
	}

	private static ResourceLocation id(String folder, ResourceLocation texture) {
		return ResourceLocation.fromNamespaceAndPath("damascium", folder + texture.getNamespace() + "/" + texture.getPath());
	}

	/** @return the ragged leaves for a texture, or null if there are none */
	static TextureAtlasSprite ragged(TextureAtlas atlas, TextureAtlasSprite leaves) {
		return find(atlas, id(RAGGED, leaves.contents().name()));
	}

	static TextureAtlasSprite hair(TextureAtlas atlas, TextureAtlasSprite wool) {
		return find(atlas, id(HAIR, wool.contents().name()));
	}

	private static TextureAtlasSprite find(TextureAtlas atlas, ResourceLocation name) {
		var sprite = atlas.getSprite(name);
		return sprite.contents().name().equals(name) ? sprite : null;
	}

	/** The same leaves next to and above each other, cut to the shape of a bush. */
	static NativeImage ragged(NativeImage leaves, int size) {
		int kept = Math.min(size, LARGEST);
		int step = size / kept;
		var result = new NativeImage(BLOCKS * kept, BLOCKS * kept, false);
		for (int y = 0; y < BLOCKS * kept; y++) {
			for (int x = 0; x < BLOCKS * kept; x++) {
				int color = leaves.getPixelRGBA((x + kept / 2) % kept * step, (y + kept / 2) % kept * step);
				// The holes of small textures are as large as their texels, those of large ones not smaller than that
				float fray = (random(x * USUAL / kept, y * USUAL / kept) - 0.5F) * 2 * FRAY;
				boolean isBush = isBush((x + 0.5F) / kept - 1, (y + 0.5F) / kept - 1, fray);
				result.setPixelRGBA(x, y, isBush ? color : color & 0xFFFFFF);
			}
		}
		return result;
	}

	/** @param x from -1 to 1, like y */
	private static boolean isBush(float x, float y, float fray) {
		if (Mth.length(x, y) + fray < CORE) {
			return true;
		}
		for (int twig = 0; twig < TWIGS; twig++) {
			double angle = 2 * Math.PI * (twig + 0.6 * random(twig, 3)) / TWIGS;
			float far = 0.55F + 0.1F * random(twig, 5);
			float radius = 0.2F + 0.1F * random(twig, 7);
			if (Mth.length(x - far * Math.cos(angle), y - far * Math.sin(angle)) + fray < radius) {
				return true;
			}
		}
		return false;
	}

	/** Two layers side by side, both with gaps between the hairs. */
	static NativeImage hair(NativeImage wool, int size) {
		int kept = Math.min(size, LARGEST);
		int step = size / kept;
		var result = new NativeImage(DENSITY.length * kept, kept, false);
		for (int layer = 0; layer < DENSITY.length; layer++) {
			for (int y = 0; y < kept; y++) {
				for (int x = 0; x < kept; x++) {
					int color = brighter(wool.getPixelRGBA(x * step, y * step), BRIGHTNESS[layer]);
					// Hairs of the upper layer grow out of the lower one
					boolean isHair = random(x, y) < DENSITY[layer];
					result.setPixelRGBA(layer * kept + x, y, isHair ? color : color & 0xFFFFFF);
				}
			}
		}
		return result;
	}

	private static int brighter(int color, float by) {
		int result = color & 0xFF000000;
		for (int shift = 0; shift < 24; shift += 8) {
			result |= Math.min(255, Math.round((color >> shift & 255) * by)) << shift;
		}
		return result;
	}

	/** @return from 0 to 1, always the same for the same place */
	private static float random(int x, int y) {
		long mixed = (x * 0x9E3779B97F4A7C15L ^ y * 0xC2B2AE3D27D4EB4FL) * 0xD6E8FEB86659FD93L;
		return ((mixed ^ mixed >>> 32) * 0xD6E8FEB86659FD93L >>> 40) / (float) (1 << 24);
	}
}
