package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.AddressMode;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.io.IOException;
import java.nio.ByteBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryUtil;

/** Draws the rain and snow Minecraft has written, without the empty parts in between. See docs/PROOF.md, lemma 35, and O9 of older.md. */
public final class Rain {
	private static final int CURTAIN_BYTES = 4 * RainColumns.CORNER;
	private static final int LARGEST = 2048 * 2048;
	/** Minecraft's shader throws away what is below 0.1. */
	private static final int VISIBLE = 26;

	private static final Matrix4f VIEW = new Matrix4f();
	private static final Picture RAIN = new Picture("rain");
	private static final Picture SNOW = new Picture("snow");

	public static boolean on = true;
	private static long memory;
	private static long memoryBytes;
	/** Whether what Minecraft has uploaded last are streaks of ours. */
	private static boolean isReady;
	private static GpuBufferSlice transform;
	private static int rain;
	private static int snow;

	/** One of Minecraft's two pictures, and where something is to be seen in it. */
	private static final class Picture {
		private final Identifier file;
		/** The one that was looked at last. There is a new one whenever resources are loaded. */
		private GpuTextureView view;
		private GpuSampler sampler;
		/** Null for a picture that Minecraft has to draw. */
		private TextureStreaks streaks;
		private GpuBuffer boxes;

		Picture(String name) {
			file = Identifier.withDefaultNamespace("textures/environment/" + name + ".png");
		}

		/** @return whether it can be drawn in streaks */
		boolean look() {
			var pictures = Minecraft.getInstance().getTextureManager().getTexture(file);
			if (pictures.textureView() != view) {
				view = pictures.textureView();
				sampler = pictures.sampler();
				streaks = isPlain() ? read() : null;
				if (streaks != null) {
					upload();
				}
			}
			return streaks != null;
		}

		private boolean isPlain() {
			return sampler.getMinFilter() == FilterMode.NEAREST && sampler.getMagFilter() == FilterMode.NEAREST
					&& sampler.getAddressModeU() == AddressMode.REPEAT && sampler.getAddressModeV() == AddressMode.REPEAT;
		}

		/** The card does not give a texture back that was not made for it, so this reads the file once more. */
		private TextureStreaks read() {
			try (var stream = Minecraft.getInstance().getResourceManager().open(file); var picture = NativeImage.read(stream)) {
				int width = picture.getWidth();
				int height = picture.getHeight();
				if (width != view.getWidth(0) || height != view.getHeight(0) || width * height > LARGEST) {
					return null;
				}
				var visible = new boolean[width * height];
				for (int i = 0; i < visible.length; i++) {
					visible[i] = (picture.getPixel(i % width, i / width) >>> 24) >= VISIBLE;
				}
				return TextureStreaks.of(visible, width, height);
			} catch (IOException missing) {
				return null;
			}
		}

		private void upload() {
			var bytes = MemoryUtil.memAlloc(TextureStreaks.MOST * 16);
			for (int i = 0; i < TextureStreaks.MOST; i++) {
				streaks.streaks()[i].get(16 * i, bytes);
			}
			if (boxes != null) {
				boxes.close();
			}
			boxes = RenderSystem.getDevice().createBuffer(() -> "Damascium streaks", GpuBuffer.USAGE_UNIFORM, bytes);
			MemoryUtil.memFree(bytes);
		}
	}

	private Rain() {}

	/** @return whether Minecraft may leave rain and snow to this class */
	public static boolean isOurs() {
		return on && Engine.current() != null && !PackSource.isOn() && RainPipelines.work();
	}

	/** The picture that is about to be drawn has its view now. */
	public static void look() {
		RainColumns.look(view());
	}

	/** @return whether the rain that Minecraft has prepared last is drawn by this class */
	public static boolean isReady() {
		return isReady;
	}

	private static Matrix4f view() {
		return Engine.current().projection().mul(RenderSystem.getModelViewMatrixCopy(), VIEW);
	}

	/**
	 * @param reach how many blocks up and down Minecraft lets it rain
	 * @return false if nobody can see the rain in this column of blocks
	 */
	public static boolean isInView(int x, int z, Vec3 camera, int reach) {
		int middle = Mth.floor(camera.y);
		return RainColumns.isInView((float) (x + 0.5 - camera.x), (float) (z + 0.5 - camera.z), (float) (middle - reach - camera.y),
				(float) (middle + reach - camera.y));
	}

	/**
	 * @param curtains what Minecraft is about to upload, first those of rain and then those of snow
	 * @return what it has to upload instead, or null if it has to draw them itself
	 */
	public static ByteBuffer read(ByteBuffer curtains, int ofRain, int ofSnow) {
		isReady = false;
		int all = ofRain + ofSnow;
		if (!isOurs() || curtains.remaining() != all * CURTAIN_BYTES || ofRain > 0 && !RAIN.look() || ofSnow > 0 && !SNOW.look()) {
			return null;
		}
		if (memoryBytes < RainColumns.most(all)) {
			memoryBytes = RainColumns.most(all);
			memory = MemoryUtil.nmemReallocChecked(memory, memoryBytes);
		}
		long from = MemoryUtil.memAddress(curtains);
		var view = view();
		rain = RainColumns.read(from, ofRain, view, memory);
		snow = rain < 0 ? rain
				: RainColumns.read(from + (long) ofRain * CURTAIN_BYTES, ofSnow, view, memory + (long) rain * RainColumns.BYTES);
		if (snow < 0) {
			return null;
		}
		isReady = true;
		transform = RainPainter.transform();
		// Minecraft has no buffer without a single byte
		return MemoryUtil.memByteBuffer(memory, Math.max(1, rain + snow) * RainColumns.BYTES);
	}

	/**
	 * @param minecrafts what it draws its curtains with
	 * @param entries where it has put what {@link #read} gave it
	 * @return false if Minecraft has to do it
	 */
	public static boolean paint(RenderPass pass, RenderPipeline minecrafts, GpuBuffer entries, boolean isSnow) {
		if (!isReady) {
			return false;
		}
		var picture = isSnow ? SNOW : RAIN;
		int count = isSnow ? snow : rain;
		if (count > 0 && picture.streaks.count() > 0) {
			RainPainter.paint(pass, RainPipelines.of(minecrafts), transform, entries, isSnow ? rain : 0, count, picture.streaks.count(),
					picture.boxes,
					picture.view, picture.sampler);
		}
		return true;
	}
}
