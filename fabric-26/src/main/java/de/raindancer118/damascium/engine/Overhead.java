package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import de.raindancer118.damascium.Settings;
import java.io.IOException;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import org.lwjgl.system.MemoryUtil;

/** What the sky gets without a shader pack: the shine around the sun, and northern lights. */
final class Overhead {
	private static final String SMOKE = "/damascium/shaderpack/shaders/textures/smoke.png";
	/** The same as in night.fsh. */
	private static final int SIZE = 512;
	/** The last mipmap of the noise that aurora.glsl reads. */
	private static final int SOFTEST = 4;

	private final NorthernLights lights = new NorthernLights();
	private ScreenPass paint;
	private ScreenPass show;
	private GpuTextureView smoke;
	private Sheet night;
	/** How strong the northern lights are in this picture. */
	private float aurora;
	private int turn;

	/** @param dark how dark the sky is, 0 to 1 */
	void next(ClientLevel level, BlockPos eye, float dark) {
		var settings = Settings.get();
		aurora = 0;
		if (dark > 0 && settings.auroras > 0) {
			aurora = lights.next(NorthernLights.day(level.getDefaultClockTime()),
					settings.auroras == 2 || level.getBiome(eye).value().coldEnoughToSnow(eye, level.getSeaLevel()));
			turn++;
		}
	}

	float aurora() {
		return aurora;
	}

	int turn() {
		return turn;
	}

	/** Goes on with a quarter of the northern lights, if there are some. Not while another pass is open. */
	void paint(GpuBufferSlice numbers) {
		if (aurora <= 0) {
			return;
		}
		if (paint == null) {
			paint = new ScreenPass(ScreenPass.COVER, "night", BlendFunction.TRANSLUCENT, Sheet.LIGHT, "Smoke");
			night = new Sheet("Damascium night", Sheet.LIGHT, SIZE, SIZE);
			smoke = read();
		}
		paint.draw(night.view, numbers, ScreenPass.Read.endless(smoke));
	}

	/** In a pass that has just drawn the sky. */
	void show(RenderPass pass, GpuBufferSlice numbers, GpuTextureView nothing) {
		if (show == null) {
			show = new ScreenPass("overhead", "overhead", BlendFunction.ADDITIVE, GpuFormat.RGBA8_UNORM, "Night");
		}
		show.drawIn(pass, numbers, ScreenPass.Read.smooth(night(nothing)));
	}

	/** @return the picture of the northern lights, or the other one as long as nobody has painted any */
	GpuTextureView night(GpuTextureView nothing) {
		return night == null ? nothing : night.view;
	}

	private static GpuTextureView read() {
		try (var stream = Overhead.class.getResourceAsStream(SMOKE); var image = NativeImage.read(stream)) {
			var device = RenderSystem.getDevice();
			int width = image.getWidth();
			int height = image.getHeight();
			var texture = device.createTexture("Damascium smoke", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
					GpuFormat.RGBA8_UNORM, width, height, 1, SOFTEST + 1);
			var texels = MemoryUtil.memAlloc(4 * width * height);
			for (int i = 0; i < width * height; i++) {
				int color = image.getPixel(i % width, i / width);
				texels.put(4 * i, (byte) (color >> 16)).put(4 * i + 1, (byte) (color >> 8)).put(4 * i + 2, (byte) color)
						.put(4 * i + 3, (byte) (color >> 24));
			}
			for (int level = 0; level <= SOFTEST; level++) {
				if (level > 0) {
					Mipmaps.halve(texels, width >> level - 1, height >> level - 1);
				}
				var part = texels.slice(0, 4 * (width >> level) * (height >> level));
				device.createCommandEncoder().writeToTexture(texture, part, level, 0, 0, 0, width >> level, height >> level);
			}
			MemoryUtil.memFree(texels);
			return device.createTextureView(texture);
		} catch (IOException failure) {
			throw new IllegalStateException(failure);
		}
	}
}
