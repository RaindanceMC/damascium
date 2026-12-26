package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.*;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.engine.VideoMemory;
import de.raindancer118.damascium.shaders.PackException;
import de.raindancer118.damascium.shaders.PackProperties;
import de.raindancer118.damascium.shaders.ShaderPack;
import de.raindancer118.damascium.shaders.TextureSource;
import de.raindancer118.damascium.shaders.TextureStage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.IntSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.system.MemoryUtil;

/**
 * Textures, images and storage buffers that do not depend on what is drawn: the ones that a pack brings along or asks for.
 *
 * <p>Everything is read on any thread, {@link #upload} then brings it to the graphics card.
 */
final class Textures {
	/** @param texture its only element is the texture, 0 before {@link #create} */
	private record Image(PackProperties.Image wish, int[] texture) {}

	/** @param buffer its only element is the buffer, 0 before {@link #create} */
	private record Storage(int index, PackProperties.Storage wish, int[] buffer) {}

	/**
	 * Pixels on their way to the graphics card.
	 * @param data lets go of them
	 */
	private record Upload(int unit, IntSupplier texture, Runnable data) {}

	private static final int WHITE = 0xFFFFFFFF;
	/** Flat and without any special look, as if the resource pack had nothing for it. */
	private static final int FLAT = 0xFFFF7F7F;
	private static final int NOT_SPECIAL = 0;
	private static final int OPAQUE = 0xFF000000;
	/** What a storage buffer has at least, an empty one is an error. */
	private static final int LEAST_BYTES = 4;
	private static final ResourceLocation LIGHT_MAP = ResourceLocation.withDefaultNamespace("dynamic/light_map_1");

	private final ShaderPack pack;
	private final TextureUnits units;
	private final List<Upload> uploads = new ArrayList<>();
	/** The textures that have to be deleted, without {@link #images}. */
	private final List<Integer> own = new ArrayList<>();
	/** By unit, textures that stay the same. */
	private final Map<Integer, Integer> fixed = new HashMap<>();
	/** By unit. Textures of the game may become others while it runs. */
	private final Map<Integer, IntSupplier> borrowed = new HashMap<>();
	private final Map<TextureSource, Integer> unitsBySource = new HashMap<>();
	/** The units of samplers that only this pack has. */
	private final Map<String, Integer> samplers = new HashMap<>();
	/** The units of textures that take the place of a sampler in a stage. */
	private final Map<TextureStage, Map<String, Integer>> overrides = new HashMap<>();
	private final List<Image> images = new ArrayList<>();
	private final List<Storage> storages = new ArrayList<>();
	/** The units of textures that have, or may have, smaller versions of themselves. */
	private final Set<Integer> shrinking = new HashSet<>();
	private int nextUnit = TextureUnits.CUSTOM;
	/** Of the screen that {@link #images} and {@link #storages} were made for. */
	private int width;
	private int height;

	Textures(ShaderPack pack, TextureUnits units, int noiseResolution) throws IOException {
		this.pack = pack;
		this.units = units;
		var properties = pack.properties();
		if (properties.noise == null) {
			noise(noiseResolution);
		} else {
			load(TextureUnits.NOISE, properties.noise);
		}
		pixel(TextureUnits.WHITE, WHITE);
		pixel(TextureUnits.NORMALS, FLAT);
		pixel(TextureUnits.SPECULAR, NOT_SPECIAL);
		for (var entry : properties.customTextures.entrySet()) {
			samplers.put(entry.getKey(), unit(entry.getValue()));
		}
		for (var stage : properties.textures.entrySet()) {
			var names = new HashMap<String, Integer>();
			for (var entry : stage.getValue().entrySet()) {
				names.put(canonical(entry.getKey()), unit(entry.getValue()));
			}
			overrides.put(stage.getKey(), names);
		}
		for (var image : properties.images) {
			images.add(new Image(image, new int[1]));
			if (image.sampler() != null) {
				samplers.put(image.sampler(), nextUnit());
			}
		}
		properties.storages.forEach((index, storage) -> storages.add(new Storage(index, storage, new int[1])));
	}

	/** Color buffers have two names, a pack may use one here and the other in its shaders. */
	private static String canonical(String sampler) {
		int color = TextureUnits.color(sampler);
		return color < 0 ? sampler : "colortex" + color;
	}

	private int nextUnit() {
		if (nextUnit == TextureUnits.COUNT) {
			throw new PackException("The pack brings too many textures along");
		}
		return nextUnit++;
	}

	/** The unit where a texture is always bound, a new one if it is not there yet. */
	private int unit(TextureSource source) throws IOException {
		var known = unitsBySource.get(source);
		if (known != null) {
			return known;
		}
		int unit = nextUnit();
		unitsBySource.put(source, unit);
		if (source.fromGame()) {
			// Not the one that is bound for light, at the start of a picture there is none
			var id = source.isLightMap() ? LIGHT_MAP : ResourceLocation.parse(source.path());
			shrinking.add(unit);
			borrowed.put(unit, () -> Minecraft.getInstance().getTextureManager().getTexture(id).getId());
		} else {
			load(unit, source);
		}
		return unit;
	}

	/** For things without a texture, after somebody had put another one there. */
	void bindWhite() {
		units.bind(TextureUnits.WHITE, fixed.get(TextureUnits.WHITE));
	}

	/** The unit of a texture that takes the place of a sampler in a stage, or -1. */
	int override(TextureStage stage, String sampler) {
		return overrides.getOrDefault(stage, Map.of()).getOrDefault(canonical(sampler), -1);
	}

	/** The unit of a sampler that only this pack has, or -1. */
	int custom(String sampler) {
		return samplers.getOrDefault(sampler, -1);
	}

	/** Whether the unit belongs to one of these textures, and that is always read as it is. */
	boolean hasOneSize(int unit) {
		return (unit == TextureUnits.NOISE || unit >= TextureUnits.CUSTOM) && !shrinking.contains(unit);
	}

	/** The images by their names in the shaders. */
	void addTo(Map<String, LinkedProgram.Picture> all) {
		for (var image : images) {
			all.put(image.wish.name(), new LinkedProgram.Picture(() -> image.texture[0], image.wish.format().id));
		}
	}

	/** An image of fixed size. Its texture may become another one with the size of the window. */
	record Volume(IntSupplier texture, int width, int height, int depth) {}

	/** One of the images by its name in the shaders. */
	Volume volume(String name) {
		return images.stream().filter(image -> image.wish.name().equals(name) && !image.wish.relative()).findFirst()
				.map(image -> new Volume(() -> image.texture[0], (int) image.wish.width(), (int) image.wish.height(),
						(int) image.wish.depth()))
				.orElseThrow(() -> new PackException("There is no image." + name + " of a fixed size"));
	}

	private static int texture(int target, boolean smooth, boolean clamped) {
		int texture = glCreateTextures(target);
		int filter = smooth ? GL_LINEAR : GL_NEAREST;
		glTextureParameteri(texture, GL_TEXTURE_MIN_FILTER, filter);
		glTextureParameteri(texture, GL_TEXTURE_MAG_FILTER, filter);
		if (target != GL_TEXTURE_RECTANGLE) {
			for (int side : new int[] {GL_TEXTURE_WRAP_S, GL_TEXTURE_WRAP_T, GL_TEXTURE_WRAP_R}) {
				glTextureParameteri(texture, side, clamped ? GL_CLAMP_TO_EDGE : GL_REPEAT);
			}
		}
		return texture;
	}

	/** Notes that a texture has to be deleted. */
	private int own(int texture) {
		own.add(texture);
		return texture;
	}

	/** A texture with a single pixel. */
	private void pixel(int unit, int color) {
		uploads.add(new Upload(unit, () -> {
			int texture = own(texture(GL_TEXTURE_2D, false, false));
			glTextureStorage2D(texture, 1, GL_RGBA8, 1, 1);
			glTextureSubImage2D(texture, 0, 0, 0, 1, 1, GL_RGBA, GL_UNSIGNED_BYTE, new int[] {color});
			return texture;
		}, () -> {}));
	}

	/** The same pixels as in Iris (NativeImageBackedNoiseTexture, LGPL-3.0), because the clouds of some packs follow from them. */
	private void noise(int size) {
		var random = new Random(0);
		var pixels = MemoryUtil.memAllocInt(size * size);
		for (int x = 0; x < size; x++) {
			for (int y = 0; y < size; y++) {
				pixels.put(y * size + x, random.nextInt() | OPAQUE);
			}
		}
		uploads.add(new Upload(TextureUnits.NOISE, () -> {
			int texture = own(texture(GL_TEXTURE_2D, true, false));
			glTextureStorage2D(texture, 1, GL_RGBA8, size, size);
			unpackTightly();
			glTextureSubImage2D(texture, 0, 0, 0, size, size, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
			return texture;
		}, () -> MemoryUtil.memFree(pixels)));
	}

	/** Whatever was uploaded last may have left other steps behind. */
	private static void unpackTightly() {
		glPixelStorei(GL_UNPACK_ROW_LENGTH, 0);
		glPixelStorei(GL_UNPACK_SKIP_ROWS, 0);
		glPixelStorei(GL_UNPACK_SKIP_PIXELS, 0);
		glPixelStorei(GL_UNPACK_ALIGNMENT, 1);
		RenderSystem.glBindBuffer(GL_PIXEL_UNPACK_BUFFER, 0);
	}

	private void load(int unit, TextureSource source) throws IOException {
		if (source.fromGame()) {
			throw new PackException("The noise has to be a file of the pack: " + source.path());
		}
		var filter = pack.filter(source);
		if (filter.mipmap()) {
			shrinking.add(unit);
		}
		byte[] bytes = pack.file(source.path());
		if (source.raw() == null) {
			loadImage(unit, bytes, filter);
		} else {
			loadRaw(unit, bytes, source, filter);
		}
	}

	private void loadImage(int unit, byte[] bytes, ShaderPack.Filter filter) throws IOException {
		var image = NativeImage.read(new ByteArrayInputStream(bytes));
		uploads.add(new Upload(unit, () -> {
			int texture = own(texture(GL_TEXTURE_2D, filter.blur(), filter.clamp()));
			glTextureStorage2D(texture, levels(filter, image.getWidth(), image.getHeight()), GL_RGBA8, image.getWidth(), image.getHeight());
			unpackTightly();
			glTextureSubImage2D(texture, 0, 0, 0, image.getWidth(), image.getHeight(), GL_RGBA, GL_UNSIGNED_BYTE, image.getPixelsRGBA());
			shrink(texture, filter);
			return texture;
		}, image::close));
	}

	private void loadRaw(int unit, byte[] bytes, TextureSource source, ShaderPack.Filter filter) {
		var raw = source.raw();
		if (bytes.length < raw.bytes()) {
			throw new PackException(source.path() + " has " + bytes.length + " bytes instead of " + raw.bytes());
		}
		int target = switch (raw.target()) {
			case "TEXTURE_1D" -> GL_TEXTURE_1D;
			case "TEXTURE_3D" -> GL_TEXTURE_3D;
			case "TEXTURE_RECTANGLE" -> GL_TEXTURE_RECTANGLE;
			default -> GL_TEXTURE_2D;
		};
		var data = MemoryUtil.memAlloc(bytes.length).put(bytes).flip();
		uploads.add(new Upload(unit, () -> {
			int texture = own(texture(target, filter.blur() && !raw.format().integer, filter.clamp()));
			fill(target, texture, raw, target == GL_TEXTURE_2D ? levels(filter, raw.width(), raw.height()) : 1, data);
			if (target == GL_TEXTURE_2D) {
				shrink(texture, filter);
			}
			return texture;
		}, () -> MemoryUtil.memFree(data)));
	}

	/** How many sizes of a texture there are. */
	private static int levels(ShaderPack.Filter filter, int width, int height) {
		return filter.mipmap() ? Integer.SIZE - Integer.numberOfLeadingZeros(Math.max(width, height)) : 1;
	}

	/** Makes the smaller sizes, if there are any. */
	private static void shrink(int texture, ShaderPack.Filter filter) {
		if (filter.mipmap()) {
			glTextureParameteri(texture, GL_TEXTURE_MIN_FILTER, filter.blur() ? GL_LINEAR_MIPMAP_LINEAR : GL_NEAREST_MIPMAP_NEAREST);
			glGenerateTextureMipmap(texture);
		}
	}

	/** @param levels only textures with two sides may have more than one */
	private static void fill(int target, int texture, TextureSource.Raw raw, int levels, ByteBuffer data) {
		unpackTightly();
		int format = GlTextures.sizedFormat(raw.format());
		switch (target) {
			case GL_TEXTURE_1D -> {
				glTextureStorage1D(texture, 1, format, raw.width());
				glTextureSubImage1D(texture, 0, 0, raw.width(), raw.pixels().format(), raw.pixels().type(), data);
			}
			case GL_TEXTURE_3D -> {
				glTextureStorage3D(texture, 1, format, raw.width(), raw.height(), raw.depth());
				glTextureSubImage3D(texture, 0, 0, 0, 0, raw.width(), raw.height(), raw.depth(), raw.pixels().format(), raw.pixels().type(),
						data);
			}
			default -> {
				glTextureStorage2D(texture, levels, format, raw.width(), raw.height());
				glTextureSubImage2D(texture, 0, 0, 0, raw.width(), raw.height(), raw.pixels().format(), raw.pixels().type(), data);
			}
		}
	}

	/** To be called once, before the first picture. */
	void upload() {
		uploads.forEach(upload -> fixed.put(upload.unit, upload.texture.getAsInt()));
		forgetPixels();
	}

	/** Instead of {@link #delete} if nothing ever came to the graphics card. */
	void forgetPixels() {
		uploads.forEach(upload -> upload.data.run());
		uploads.clear();
	}

	/** Before {@link #create}: takes over the images and buffers of another version of the same pack that are no different here. */
	void continueFrom(Textures before) {
		width = before.width;
		height = before.height;
		for (var image : images) {
			before.images.stream().filter(other -> other.wish.equals(image.wish)).findFirst()
					.ifPresent(other -> move(other.texture, image.texture));
		}
		for (var storage : storages) {
			before.storages.stream().filter(other -> other.index == storage.index && other.wish.equals(storage.wish)).findFirst()
					.ifPresent(other -> move(other.buffer, storage.buffer));
		}
	}

	/** Now it is up to the new owner to delete it. */
	private static void move(int[] from, int[] to) {
		to[0] = from[0];
		from[0] = 0;
	}

	/** Makes what depends on the size of the screen, everything else as well when it is called for the first time. */
	void create(int width, int height) throws IOException {
		long bytes = images.stream().mapToLong(image -> bytes(image.wish, width, height)).sum();
		if (!VideoMemory.isLargeEnough(bytes)) {
			throw new PackException(
					"With these options the pack needs " + (bytes >> 20) + " MB of graphics memory, too much for this card");
		}
		boolean isOtherSize = this.width != width || this.height != height;
		this.width = width;
		this.height = height;
		for (var image : images) {
			if (image.texture[0] == 0 || isOtherSize && image.wish.relative()) {
				glDeleteTextures(image.texture[0]);
				image.texture[0] = create(image.wish, width, height);
				clear(image);
			}
		}
		for (var storage : storages) {
			if (storage.buffer[0] == 0 || isOtherSize && storage.wish.relative()) {
				glDeleteBuffers(storage.buffer[0]);
				storage.buffer[0] = create(storage.wish, width, height);
			}
		}
	}

	static long bytes(PackProperties.Image wish, int width, int height) {
		long wide = (long) (wish.relative() ? width * wish.width() : wish.width());
		long high = (long) (wish.relative() ? height * wish.height() : wish.height());
		return wide * high * (long) wish.depth() * wish.format().bytes();
	}

	private static int create(PackProperties.Image wish, int width, int height) {
		int target = switch (wish.dimensions()) {
			case 1 -> GL_TEXTURE_1D;
			case 2 -> GL_TEXTURE_2D;
			default -> GL_TEXTURE_3D;
		};
		int texture = texture(target, !wish.format().integer, true);
		int format = GlTextures.sizedFormat(wish.format());
		int wide = (int) (wish.relative() ? width * wish.width() : wish.width());
		int high = (int) (wish.relative() ? height * wish.height() : wish.height());
		switch (target) {
			case GL_TEXTURE_1D -> glTextureStorage1D(texture, 1, format, wide);
			case GL_TEXTURE_2D -> glTextureStorage2D(texture, 1, format, wide, high);
			default -> glTextureStorage3D(texture, 1, format, wide, high, (int) wish.depth());
		}
		return texture;
	}

	private int create(PackProperties.Storage wish, int width, int height) throws IOException {
		long bytes = wish.bytes();
		if (wish.relative()) {
			bytes *= (long) (width * wish.scaleX()) * (long) (height * wish.scaleY());
		}
		int buffer = glCreateBuffers();
		glNamedBufferStorage(buffer, Math.max(bytes, LEAST_BYTES), GL_DYNAMIC_STORAGE_BIT);
		glClearNamedBufferData(buffer, GL_R8UI, GL_RED_INTEGER, GL_UNSIGNED_BYTE, new int[1]);
		if (wish.file() != null) {
			byte[] start = pack.file(wish.file());
			int size = (int) Math.min(start.length, bytes);
			var data = MemoryUtil.memAlloc(size).put(start, 0, size).flip();
			glNamedBufferSubData(buffer, 0, data);
			MemoryUtil.memFree(data);
		}
		return buffer;
	}

	/** Empties it. */
	private static void clear(Image image) {
		var format = image.wish.format();
		glClearTexImage(image.texture[0], 0, format.integer ? GL_RED_INTEGER : GL_RED, format.integer ? GL_UNSIGNED_INT : GL_FLOAT,
				(int[]) null);
	}

	/** At the start of each picture. */
	void begin() {
		for (var image : images) {
			if (image.wish.clear()) {
				clear(image);
			}
			if (image.wish.sampler() != null) {
				units.bind(samplers.get(image.wish.sampler()), image.texture[0]);
			}
		}
		fixed.forEach(units::bind);
		borrowed.forEach((unit, texture) -> units.bind(unit, texture.getAsInt()));
	}

	/** @return the texture that says nothing special about a surface, for each kind of {@link SurfaceMap} */
	int[] plainSurfaces() {
		return new int[] {fixed.get(TextureUnits.NORMALS), fixed.get(TextureUnits.SPECULAR)};
	}

	/** Others may have used the bindings since the last program. */
	void bindStorages() {
		for (var storage : storages) {
			glBindBufferBase(GL_SHADER_STORAGE_BUFFER, storage.index, storage.buffer[0]);
		}
	}

	boolean hasStorages() {
		return !storages.isEmpty();
	}

	/** The buffer that a pack has declared under this number. */
	int storage(int index) {
		return storages.stream().filter(storage -> storage.index == index).findFirst().map(storage -> storage.buffer[0])
				.orElseThrow(() -> new PackException("There is no bufferObject." + index));
	}

	void delete() {
		forgetPixels();
		own.forEach(GL11C::glDeleteTextures);
		images.forEach(image -> glDeleteTextures(image.texture[0]));
		storages.forEach(storage -> glDeleteBuffers(storage.buffer[0]));
	}
}
