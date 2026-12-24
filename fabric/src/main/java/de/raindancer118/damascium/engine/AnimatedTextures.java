package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.platform.GlConst;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.batch.RingBuffer;
import de.raindancer118.damascium.batch.CutoutTextures;
import de.raindancer118.damascium.mixin.NativeImageAccessor;
import it.unimi.dsi.fastutil.ints.Int2BooleanOpenHashMap;
import net.minecraft.client.renderer.texture.SpriteContents;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL21C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL42C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.opengl.GL45C;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.LoggerFactory;

/** Moving textures get their next pictures with one command for all of them. Lemma 18. */
public final class AnimatedTextures {
	/** For comparisons. */
	public static boolean on = true;

	/** Sizes of the atlas that moving.csh can write. */
	static final int LEVELS = 5;
	/** For less it is not worth to start a shader. */
	private static final int FEW = 4;
	/** Groups every graphics card can start at once. */
	private static final int MOST = 65535;
	private static final int CHECKED = 128;
	private static final int ALIGN = 256;

	private static final TexturePatches PATCHES = new TexturePatches();
	private static final FrameBlend BLEND = new FrameBlend();
	/** Whether the shader reaches an atlas, by its number. */
	private static final Int2BooleanOpenHashMap REACHED = new Int2BooleanOpenHashMap();
	private static Boolean supported;
	private static RingBuffer ring;
	/** The atlas that gets its next pictures right now, or 0. */
	private static int atlas;
	private static boolean isWritten;
	private static boolean hasMipmaps;
	/**
	 * Whether the shader still holds an atlas. With NVIDIA every little picture that Minecraft itself sends to it takes a millisecond then.
	 */
	private static boolean isHeld;

	private AnimatedTextures() {}

	private static boolean isSupported() {
		if (supported == null) {
			supported = !GpuFeatures.OLD && GL.getCapabilities().glGetTextureSubImage != 0;
		}
		return supported;
	}

	/**
	 * Minecraft asks for just any format with four colours, which Mesa does not let shaders write. Everybody makes this one of it. The new
	 * atlas is bound and still empty.
	 */
	public static void create(int levels, int width, int height) {
		if (isSupported()) {
			for (int level = 0; level <= levels; level++) {
				GlStateManager._texImage2D(GL11C.GL_TEXTURE_2D, level, GL11C.GL_RGBA8, width >> level, height >> level, 0, GL11C.GL_RGBA,
						GL11C.GL_UNSIGNED_BYTE, null);
			}
		}
	}

	public static void begin(int texture) {
		atlas = on && isSupported() && Settings.get().renderer && REACHED.getOrDefault(texture, true) ? texture : 0;
		if (atlas == 0 && isHeld) {
			isHeld = false;
			for (int level = 0; level < LEVELS; level++) {
				GL42C.glBindImageTexture(level, 0, 0, false, 0, GL15C.GL_WRITE_ONLY, GL11C.GL_RGBA8);
			}
		}
	}

	public static void end() {
		if (atlas != 0 && isWritten) {
			send();
			GL45C.glTextureParameteri(atlas, GL11C.GL_TEXTURE_MIN_FILTER, hasMipmaps ? GL11C.GL_NEAREST_MIPMAP_LINEAR : GL11C.GL_NEAREST);
			GL45C.glTextureParameteri(atlas, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_NEAREST);
			CutoutTextures.uploaded(atlas, 0, 0, 0, 0);
		}
		atlas = 0;
		isWritten = false;
	}

	/**
	 * @param mipmap whether the texture has smaller sizes.
	 * @return whether the pixels are taken care of
	 */
	public static boolean takes(NativeImage image, int level, int x, int y, int fromX, int fromY, int width, int height, boolean mipmap) {
		if (atlas == 0 || level >= LEVELS || !isReadable(image, fromX, fromY, width, height)) {
			return false;
		}
		long to = place(level, x, y, width, height);
		for (int row = 0; row < height; row++) {
			MemoryUtil.memCopy(pixel(image, fromX, fromY + row), to + 4L * row * width, 4L * width);
		}
		hasMipmaps = mipmap;
		return true;
	}

	/**
	 * Does what InterpolationData.uploadInterpolatedFrame does.
	 * @return false if Minecraft has to
	 */
	public static boolean blends(SpriteContents contents, SpriteContents.Ticker ticker, int x, int y) {
		var images = contents.byMipLevel;
		if (atlas == 0 || images.length > LEVELS) {
			return false;
		}
		var texture = ticker.animationInfo;
		var frame = texture.frames.get(ticker.frame);
		int now = frame.index;
		int next = texture.frames.get((ticker.frame + 1) % texture.frames.size()).index;
		if (now == next) {
			return true;
		}
		int width = contents.width();
		int height = contents.height();
		int nowX = texture.getFrameX(now) * width;
		int nowY = texture.getFrameY(now) * height;
		int nextX = texture.getFrameX(next) * width;
		int nextY = texture.getFrameY(next) * height;
		int levels = 0;
		for (; levels < images.length && width >> levels > 0 && height >> levels > 0; levels++) {
			var image = images[levels];
			if (!isReadable(image, nowX >> levels, nowY >> levels, width >> levels, height >> levels)
					|| !isReadable(image, nextX >> levels, nextY >> levels, width >> levels, height >> levels)) {
				return false;
			}
		}
		BLEND.share(ticker.subFrame, frame.time);
		for (int level = 0; level < levels; level++) {
			int rowLength = width >> level;
			long to = place(level, x >> level, y >> level, rowLength, height >> level);
			for (int row = 0; row < height >> level; row++) {
				BLEND.row(pixel(images[level], nowX >> level, (nowY >> level) + row),
						pixel(images[level], nextX >> level, (nextY >> level) + row), to + 4L * row * rowLength, rowLength);
			}
		}
		hasMipmaps = images.length > 1;
		if (SpriteOpacity.hasHoles(contents)) {
			Engine.texturesChanged();
		}
		return true;
	}

	private static boolean isReadable(NativeImage image, int x, int y, int width, int height) {
		return image.format() == NativeImage.Format.RGBA && ((NativeImageAccessor) (Object) image).damascium$pixels() != 0
				&& x + width <= image.getWidth() && y + height <= image.getHeight() && TexturePatches.tiles(width, height) <= MOST;
	}

	private static long pixel(NativeImage image, int x, int y) {
		return ((NativeImageAccessor) (Object) image).damascium$pixels() + 4L * ((long) y * image.getWidth() + x);
	}

	private static long place(int level, int x, int y, int width, int height) {
		if (!PATCHES.isFree(level, x, y) || PATCHES.count() + TexturePatches.tiles(width, height) > MOST) {
			send();
		}
		isWritten = true;
		return PATCHES.add(level, x, y, width, height);
	}

	private static void send() {
		if (PATCHES.count() < FEW) {
			sendSingly();
		} else {
			sendTogether();
			if (!REACHED.containsKey(atlas)) {
				boolean arrived = haveArrived();
				REACHED.put(atlas, arrived);
				if (!arrived) {
					LoggerFactory.getLogger("Damascium").warn(
							"This graphics driver does not let shaders write texture {}, its moving parts are sent one by one", atlas);
					sendSingly();
				}
			}
		}
		PATCHES.clear();
	}

	static Program program() {
		return Program.compute("moving");
	}

	private static void sendTogether() {
		if (ring == null) {
			ring = new RingBuffer(1024 * ALIGN);
		}
		int count = PATCHES.count();
		int tileBytes = 16 * count;
		int pixelsAt = (tileBytes + ALIGN - 1) / ALIGN * ALIGN;
		int pixelBytes = 4 * PATCHES.used();
		int at = ring.take(pixelsAt + pixelBytes, ALIGN);
		MemoryUtil.memIntBuffer(ring.address(at), 4 * count).put(PATCHES.tiles(), 0, 4 * count);
		MemoryUtil.memCopy(PATCHES.pixels(), ring.address(at + pixelsAt), pixelBytes);

		program().use();
		for (int level = 0; level < (hasMipmaps ? LEVELS : 1); level++) {
			GL42C.glBindImageTexture(level, atlas, level, false, 0, GL15C.GL_WRITE_ONLY, GL11C.GL_RGBA8);
		}
		isHeld = true;
		GL30C.glBindBufferRange(GL43C.GL_SHADER_STORAGE_BUFFER, 0, ring.id(), at, tileBytes);
		GL30C.glBindBufferRange(GL43C.GL_SHADER_STORAGE_BUFFER, 1, ring.id(), at + pixelsAt, pixelBytes);
		// Everything drawn so far still reads the last pictures
		GL42C.glMemoryBarrier(GL42C.GL_SHADER_IMAGE_ACCESS_BARRIER_BIT);
		GL43C.glDispatchCompute(count, 1, 1);
		GL42C.glMemoryBarrier(GL42C.GL_TEXTURE_FETCH_BARRIER_BIT | GL42C.GL_TEXTURE_UPDATE_BARRIER_BIT);
		GlStateManager._glUseProgram(0);
	}

	private static void sendSingly() {
		GlStateManager._pixelStore(GlConst.GL_UNPACK_SKIP_PIXELS, 0);
		GlStateManager._pixelStore(GlConst.GL_UNPACK_SKIP_ROWS, 0);
		GlStateManager._pixelStore(GlConst.GL_UNPACK_ALIGNMENT, 4);
		int[] tiles = PATCHES.tiles();
		for (int at = 0; at < 4 * PATCHES.count(); at += 4) {
			GlStateManager._pixelStore(GlConst.GL_UNPACK_ROW_LENGTH, tiles[at + 3]);
			GL45C.nglTextureSubImage2D(atlas, tiles[at + 1] & 7, tiles[at] & 0xFFFF, tiles[at] >>> 16, tiles[at + 1] >> 8 & 15,
					tiles[at + 1] >> 12 & 15, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, PATCHES.pixels() + 4L * tiles[at + 2]);
		}
		GlStateManager._pixelStore(GlConst.GL_UNPACK_ROW_LENGTH, 0);
	}

	/** Not every driver has to understand the format of the atlas in the same way, so the first tiles are read back once. */
	private static boolean haveArrived() {
		GL15C.glBindBuffer(GL21C.GL_PIXEL_PACK_BUFFER, 0);
		GL11C.glPixelStorei(GL11C.GL_PACK_ALIGNMENT, 4);
		int[] tiles = PATCHES.tiles();
		long read = MemoryUtil.nmemAllocChecked(4 * 64);
		boolean same = true;
		for (int at = 0; at < 4 * Math.min(PATCHES.count(), CHECKED); at += 4) {
			int width = tiles[at + 1] >> 8 & 15;
			int height = tiles[at + 1] >> 12 & 15;
			GL45C.nglGetTextureSubImage(atlas, tiles[at + 1] & 7, tiles[at] & 0xFFFF, tiles[at] >>> 16, 0, width, height, 1, GL11C.GL_RGBA,
					GL11C.GL_UNSIGNED_BYTE, 4 * 64, read);
			for (int i = 0; i < width * height; i++) {
				same &= MemoryUtil.memGetInt(read + 4L * i) == MemoryUtil
						.memGetInt(PATCHES.pixels() + 4L * (tiles[at + 2] + i / width * tiles[at + 3] + i % width));
			}
		}
		MemoryUtil.nmemFree(read);
		return same;
	}
}
