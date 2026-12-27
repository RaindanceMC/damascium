package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.AddressMode;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import de.raindancer118.damascium.vulkan.Software;
import java.nio.ByteBuffer;
import java.util.OptionalDouble;
import java.util.Random;
import java.util.function.IntUnaryOperator;
import net.minecraft.client.renderer.GlobalSettingsUniform;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

/** A small picture, and all that Minecraft binds while it draws terrain. Textures are noise, so every shift shows. */
final class Canvas {
	static final int SIZE = 256;
	private static final int MIPS = 3;
	private static final int TARGET = GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_SRC
			| GpuTexture.USAGE_COPY_DST;
	private static final int TEXTURE = GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST;

	/** Settings of the player that choose other shaders. */
	record Mode(boolean improvedFog, boolean cloudsInFog, boolean wireframe, boolean oit, boolean waterMask) {}

	private final GpuDevice device;
	final GpuTextureView atlas;
	/** Lines run along the edges of textures, where a hole would be there or not by chance. */
	final GpuTextureView withoutHoles;
	final GpuTextureView lightmap;
	final GpuTextureView sky;
	final GpuTextureView clouds;
	final GpuTextureView cloudsDepth;
	final GpuTextureView waterMask;
	final GpuTextureView color;
	final GpuTextureView depth;
	final GpuSampler sampler;
	private final Passes passes;
	private final GpuBuffer fog;
	private final GpuBuffer back;
	private final ProjectionMatrixBuffer projection;
	private final GlobalSettingsUniform globals;

	Canvas(GpuDevice device) throws Exception {
		this.device = device;
		var random = new Random(11);
		// Opaque, with holes, and in between
		atlas = noise(random, Looks.ATLAS_WIDTH, Looks.atlasHeight, MIPS, Software.COLOR, color -> switch (color >>> 30) {
			case 0 -> color & 0xFFFFFF;
			case 1 -> color;
			default -> color | 0xFF000000;
		});
		withoutHoles = noise(random, Looks.ATLAS_WIDTH, Looks.atlasHeight, MIPS, Software.COLOR, color -> color | 0xFF000000);
		lightmap = noise(random, 16, 16, 1, Software.COLOR, color -> color | 0xFF606060);
		sky = noise(random, SIZE, SIZE, 1, Software.COLOR, color -> color | 0xFF000000);
		clouds = noise(random, SIZE, SIZE, 1, Software.COLOR, color -> color);
		cloudsDepth = target(Software.DEPTH);
		waterMask = noise(random, SIZE, SIZE, 1, Software.NUMBER, color -> Float.floatToRawIntBits((color & 3) == 0 ? 1 : -1));
		color = target(Software.COLOR);
		depth = target(Software.DEPTH);
		device.createCommandEncoder().clearDepthTexture(cloudsDepth.texture(), 0.002);
		sampler = device.createSampler(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE, FilterMode.LINEAR, FilterMode.LINEAR, 1,
				OptionalDouble.empty());
		var values = Std140Builder.intoBuffer(MemoryUtil.memCalloc(48));
		values.putVec4(new Vector4f(0.7F, 0.8F, 1, 1)).putFloat(10).putFloat(90).putFloat(30).putFloat(60).putFloat(90).putFloat(90);
		var data = values.get();
		data.clear();
		fog = device.createBuffer(() -> "fog", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, data);
		MemoryUtil.memFree(data);
		back = device.createBuffer(() -> "back", GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST, 4L * SIZE * SIZE);
		projection = new ProjectionMatrixBuffer("test");
		globals = new GlobalSettingsUniform();
		RenderSystem.setShaderFog(fog.slice());
		passes = new Passes(device, this);
	}

	GpuTextureView target(GpuFormat format) {
		return device.createTextureView(device.createTexture(format::name, TARGET, format, SIZE, SIZE, 1, 1));
	}

	private GpuTextureView noise(Random random, int width, int height, int mips, GpuFormat format, IntUnaryOperator pixel) {
		var texture = device.createTexture(() -> "noise", TEXTURE, format, width, height, 1, mips);
		for (int mip = 0; mip < mips; mip++) {
			ByteBuffer data = MemoryUtil.memAlloc(4 * (width >> mip) * (height >> mip));
			while (data.hasRemaining()) {
				data.putInt(pixel.applyAsInt(random.nextInt()));
			}
			Software.write(texture, data.flip(), mip, width >> mip, height >> mip);
			MemoryUtil.memFree(data);
		}
		return device.createTextureView(texture);
	}

	/** Before the terrain is prepared. */
	void look(Matrix4f projection, Vec3 camera) {
		RenderSystem.setProjectionMatrix(this.projection.getBuffer(projection), com.mojang.blaze3d.ProjectionType.PERSPECTIVE);
		Passes.look(globals, camera);
	}

	/**
	 * One number per pixel.
	 * @param depths the bits of floats
	 */
	record Picture(int[] colors, int[] depths) {}

	Picture draw(Object terrain, Mode mode) {
		return draw(terrain, mode, true);
	}

	/**
	 * Like Minecraft does it.
	 * @param terrain ours or Minecraft's.
	 * @param twice whether the terrain gets the pass of its own it may ask for
	 */
	Picture draw(Object terrain, Mode mode, boolean twice) {
		passes.draw(terrain, mode, twice);
		return new Picture(read(color), read(depth));
	}

	int[] read(GpuTextureView picture) {
		Passes.copy(device, picture.texture(), back);
		return Software.read(back, SIZE * SIZE);
	}
}
