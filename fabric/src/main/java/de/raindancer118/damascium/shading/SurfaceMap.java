package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.*;

import com.mojang.blaze3d.platform.NativeImage;
import de.raindancer118.damascium.mixin.NativeImageAccessor;
import de.raindancer118.damascium.mixin.SpriteContentsAccessor;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * One texture for the graphics card with what a resource pack says about the surfaces of another one: either their slopes, or how they
 * shine. It has the size of the other one, so the coordinates of a vertex fit both.
 */
final class SurfaceMap {
	/** What there can be next to a texture. */
	enum Kind {
		/** The slope in red and green, how deep it is in alpha. */
		NORMALS("_n", TextureUnits.NORMALS, new float[] {0.5F, 0.5F, 1, 1}),
		/** Smoothness, metal, what is below the surface, and glow. */
		SPECULAR("_s", TextureUnits.SPECULAR, new float[4]);

		final int unit;
		private final String suffix;
		/** Where a resource pack says nothing. */
		private final float[] nothing;

		Kind(String suffix, int unit, float[] nothing) {
			this.suffix = suffix;
			this.unit = unit;
			this.nothing = nothing;
		}

		/** @param texture like "minecraft:textures/entity/bat.png" */
		ResourceLocation file(ResourceLocation texture) {
			String path = texture.getPath();
			int end = path.endsWith(".png") ? path.length() - ".png".length() : path.length();
			return texture.withPath(path.substring(0, end) + suffix + ".png");
		}

		/** @param sprite like "minecraft:block/stone" */
		ResourceLocation fileOfSprite(ResourceLocation sprite) {
			return sprite.withPath("textures/" + sprite.getPath() + suffix + ".png");
		}
	}

	/**
	 * The picture of one sprite on its way into the atlas.
	 *
	 * @param images its sizes, each of them half as large as the one before. All frames of the animation are in there
	 */
	private record Part(SpriteContents contents, int x, int y, NativeImage[] images) {
		void close() {
			for (var image : images) {
				image.close();
			}
		}
	}

	private static final Logger LOG = LoggerFactory.getLogger("Damascium");
	/** How long a picture may wait for the parts of an atlas. */
	private static final long NANOS = 1_500_000;

	private final Kind kind;
	private int texture;
	private boolean isReady;
	/** Null once all of it is there, or if there is nothing. */
	private CompletableFuture<Queue<Part>> loading;
	private int width;
	private int height;
	private int levels = 1;
	/** Those whose pictures change. */
	private final Map<SpriteContents, Part> moving = new IdentityHashMap<>();

	private SurfaceMap(Kind kind) {
		this.kind = kind;
	}

	/** Reads the map of a texture that is no atlas. Returns null if there is none. */
	static SurfaceMap ofTexture(Kind kind, ResourceLocation location) {
		var resource = Minecraft.getInstance().getResourceManager().getResource(kind.file(location));
		if (resource.isEmpty()) {
			return null;
		}
		var map = new SurfaceMap(kind);
		try (var in = resource.get().open(); var image = NativeImage.read(in)) {
			map.width = image.getWidth();
			map.height = image.getHeight();
			map.create();
			map.send(image, 0, 0, 0, 0, 0, map.width, map.height);
			map.isReady = true;
			return map;
		} catch (IOException broken) {
			LOG.warn("Cannot read {}: {}", kind.file(location), broken.getMessage());
			return null;
		}
	}

	/** Begins to read the maps of all sprites of an atlas. Until they are there, {@link #texture} says 0. */
	static SurfaceMap ofAtlas(Kind kind, Collection<TextureAtlasSprite> sprites, int width, int height, int levels) {
		var map = new SurfaceMap(kind);
		map.width = width;
		map.height = height;
		map.levels = levels;
		var all = List.copyOf(sprites);
		var resources = Minecraft.getInstance().getResourceManager();
		map.loading = CompletableFuture.supplyAsync(() -> read(kind, all, resources, levels), Util.backgroundExecutor());
		return map;
	}

	private static Queue<Part> read(Kind kind, List<TextureAtlasSprite> sprites, ResourceManager resources, int levels) {
		var parts = new ArrayList<Part>();
		for (var sprite : sprites) {
			var contents = sprite.contents();
			var resource = resources.getResource(kind.fileOfSprite(contents.name()));
			if (resource.isEmpty()) {
				continue;
			}
			try (var in = resource.get().open(); var image = NativeImage.read(in)) {
				// A map may be finer or coarser than the texture, and it may stand still while that moves
				int wide = ((SpriteContentsAccessor) (Object) contents).damascium$image().getWidth();
				int high = Math.max(contents.height(), Math.round((float) image.getHeight() * wide / image.getWidth()));
				parts.add(new Part(contents, sprite.getX(), sprite.getY(), sizes(resized(image, wide, high), levels)));
			} catch (IOException broken) {
				LOG.warn("Cannot read {}: {}", kind.fileOfSprite(contents.name()), broken.getMessage());
			}
		}
		return new ArrayDeque<>(parts);
	}

	/** Always a new image, whose pixels are taken from the closest place of the other. */
	static NativeImage resized(NativeImage from, int width, int height) {
		var to = new NativeImage(width, height, false);
		for (int y = 0; y < height; y++) {
			int fromY = (int) ((y + 0.5F) * from.getHeight() / height);
			for (int x = 0; x < width; x++) {
				to.setPixelRGBA(x, y, from.getPixelRGBA((int) ((x + 0.5F) * from.getWidth() / width), fromY));
			}
		}
		return to;
	}

	/** The image itself and its smaller sizes, as far as it can be halved. */
	static NativeImage[] sizes(NativeImage image, int levels) {
		var sizes = new ArrayList<NativeImage>();
		sizes.add(image);
		while (sizes.size() < levels && image.getWidth() % 2 == 0 && image.getHeight() % 2 == 0) {
			image = halved(image);
			sizes.add(image);
		}
		return sizes.toArray(NativeImage[]::new);
	}

	/** Each pixel is the mean of four. These are numbers and no colors, so eyes do not matter. */
	private static NativeImage halved(NativeImage from) {
		var to = new NativeImage(from.getWidth() / 2, from.getHeight() / 2, false);
		for (int y = 0; y < to.getHeight(); y++) {
			for (int x = 0; x < to.getWidth(); x++) {
				to.setPixelRGBA(x, y, mean(from.getPixelRGBA(2 * x, 2 * y), from.getPixelRGBA(2 * x + 1, 2 * y),
						from.getPixelRGBA(2 * x, 2 * y + 1), from.getPixelRGBA(2 * x + 1, 2 * y + 1)));
			}
		}
		return to;
	}

	/** Of four numbers that consist of four bytes each, byte by byte. */
	static int mean(int a, int b, int c, int d) {
		int mean = 0;
		for (int shift = 0; shift < Integer.SIZE; shift += Byte.SIZE) {
			int sum = (a >>> shift & 0xFF) + (b >>> shift & 0xFF) + (c >>> shift & 0xFF) + (d >>> shift & 0xFF);
			mean |= (sum + 2) / 4 << shift;
		}
		return mean;
	}

	/** @return 0 as long as there is nothing to see */
	int texture() {
		if (loading != null && loading.isDone()) {
			proceed();
		}
		return isReady ? texture : 0;
	}

	private void proceed() {
		if (loading.isCompletedExceptionally()) {
			LOG.warn("Cannot read what the resource packs say about surfaces", loading.exceptionNow());
			loading = null;
			return;
		}
		var parts = loading.resultNow();
		if (parts.isEmpty() && texture == 0) {
			loading = null;
			return;
		}
		if (texture == 0) {
			create();
		}
		long start = System.nanoTime();
		while (!parts.isEmpty() && System.nanoTime() - start < NANOS) {
			var part = parts.remove();
			var contents = part.contents;
			send(part, 0, 0);
			var whole = part.images[0];
			if (whole.getWidth() > contents.width() || whole.getHeight() > contents.height()) {
				moving.put(contents, part);
			} else {
				part.close();
			}
		}
		if (parts.isEmpty()) {
			loading = null;
			isReady = true;
		}
	}

	private void create() {
		texture = glCreateTextures(GL_TEXTURE_2D);
		glTextureStorage2D(texture, levels, GL_RGBA8, width, height);
		glTextureParameteri(texture, GL_TEXTURE_MIN_FILTER, levels > 1 ? GL_NEAREST_MIPMAP_LINEAR : GL_NEAREST);
		glTextureParameteri(texture, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
		for (int level = 0; level < levels; level++) {
			glClearTexImage(texture, level, GL_RGBA, GL_FLOAT, kind.nothing);
		}
	}

	/** @param fromX and fromY where the frame begins that is to be seen */
	private void send(Part part, int fromX, int fromY) {
		for (int level = 0; level < part.images.length; level++) {
			send(part.images[level], level, part.x >> level, part.y >> level, fromX >> level, fromY >> level,
					part.contents.width() >> level, part.contents.height() >> level);
		}
	}

	private void send(NativeImage image, int level, int x, int y, int fromX, int fromY, int wide, int high) {
		glPixelStorei(GL_UNPACK_ALIGNMENT, 4);
		glPixelStorei(GL_UNPACK_ROW_LENGTH, image.getWidth());
		glPixelStorei(GL_UNPACK_SKIP_PIXELS, fromX);
		glPixelStorei(GL_UNPACK_SKIP_ROWS, fromY);
		glBindBuffer(GL_PIXEL_UNPACK_BUFFER, 0);
		nglTextureSubImage2D(texture, level, x, y, wide, high, GL_RGBA, GL_UNSIGNED_BYTE,
				((NativeImageAccessor) (Object) image).damascium$pixels());
		glPixelStorei(GL_UNPACK_ROW_LENGTH, 0);
		glPixelStorei(GL_UNPACK_SKIP_PIXELS, 0);
		glPixelStorei(GL_UNPACK_SKIP_ROWS, 0);
	}

	/** A sprite shows another of its frames. */
	void moved(SpriteContents contents, int fromX, int fromY) {
		var part = moving.get(contents);
		if (part != null && fromX + contents.width() <= part.images[0].getWidth()
				&& fromY + contents.height() <= part.images[0].getHeight()) {
			send(part, fromX, fromY);
		}
	}

	void delete() {
		if (loading != null) {
			loading.thenAccept(parts -> parts.forEach(Part::close));
			loading = null;
		}
		moving.values().forEach(Part::close);
		moving.clear();
		glDeleteTextures(texture);
		texture = 0;
		isReady = false;
	}
}
