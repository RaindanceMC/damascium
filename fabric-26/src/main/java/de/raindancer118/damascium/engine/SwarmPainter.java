package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import de.raindancer118.damascium.vulkan.ComputeDevice;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

/**
 * Draws many small pictures or cubes with one command. The card gets their places once per tick and moves them in between. Blending, depth
 * and fog are those of Minecraft's particles.
 */
public final class SwarmPainter {
	/**
	 * Of one of them: old place as three floats, color; new place, light of blocks and of the sky, old alpha, mode; picture; old width and
	 * height, new ones; old angles, new ones.
	 */
	public static final int BYTES = 64;
	/** Half of the size of the largest one, in blocks. */
	public static final int LARGEST = 32;

	private static final Identifier SHADER = Identifier.fromNamespaceAndPath("damascium", "core/swarm");
	private static final VertexFormat ENTRY = VertexFormat.builder(1).addAttribute("Before", GpuFormat.RGB32_FLOAT)
			.addAttribute("Color", GpuFormat.RGBA8_UNORM).addAttribute("Now", GpuFormat.RGB32_FLOAT)
			.addAttribute("Look", GpuFormat.RGBA8_UINT).addAttribute("Picture", GpuFormat.RGBA16_UNORM)
			.addAttribute("Sizes", GpuFormat.RGBA16_UNORM).addAttribute("AnglesBefore", GpuFormat.RGB16_UNORM)
			.addAttribute("AnglesNow", 10, GpuFormat.RGB16_UNORM).build();
	private static final Map<RenderPipeline, RenderPipeline> PICTURES = new IdentityHashMap<>();
	private static final Map<RenderPipeline, RenderPipeline> CUBES = new IdentityHashMap<>();
	private static final Vector4f WHITE = new Vector4f(1);

	private final boolean isCube;
	private final int corners;
	private GpuBuffer entries;
	private int room;
	private int count;
	private GpuBufferSlice transform;

	/** @param isCube whether they are little blocks instead of pictures */
	public SwarmPainter(boolean isCube) {
		this.isCube = isCube;
		corners = isCube ? 36 : 6;
	}

	/**
	 * To be called once in each frame, before the pass that draws them.
	 *
	 * @param memory with an entry of {@link #BYTES} for each of them
	 * @param isNew whether it has changed since the last time
	 * @param x and y and z where the places are counted from, seen from the camera
	 */
	public void draw(long memory, int count, boolean isNew, float x, float y, float z, float partialTick) {
		this.count = count;
		if (count == 0) {
			return;
		}
		if (isNew || entries == null) {
			upload(memory, count);
		}
		// Nobody else reads the matrix for textures here
		transform = RenderSystem.getDynamicUniforms().writeTransform(new Matrix4f(RenderSystem.getModelViewMatrixCopy()), WHITE,
				new Vector3f(x, y, z), new Matrix4f().m00(partialTick));
	}

	private void upload(long memory, int count) {
		var device = RenderSystem.getDevice();
		if (room < count) {
			int larger = Math.max(256, Integer.highestOneBit(count) << 1);
			var buffer = ComputeDevice.buffer(device, "Damascium swarm", GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST,
					(long) larger * BYTES);
			if (entries != null) {
				entries.close();
			}
			entries = buffer;
			room = larger;
		}
		device.createCommandEncoder().writeToBuffer(entries.slice(0, (long) count * BYTES),
				MemoryUtil.memByteBuffer(memory, count * BYTES));
	}

	/** @param layer whose blending and depth it gets */
	public void paint(RenderPass pass, SingleQuadParticle.Layer layer, OitStage stage, GpuTextureView texture, GpuSampler sampler) {
		if (count == 0) {
			return;
		}
		var minecrafts = layer.pipelineProvider().apply(stage);
		var pipeline = (isCube ? CUBES : PICTURES).computeIfAbsent(minecrafts, this::like);
		pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline, pass.activeSubpass()));
		RenderSystem.bindDefaultUniforms(pass);
		pass.setUniform("DynamicTransforms", transform);
		pass.setUniform("Sampler2", Minecraft.getInstance().gameRenderer.lightmap(),
				RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
		pass.setUniform("Sampler0", texture, sampler);
		pass.setVertexBuffer(0, entries.slice());
		pass.draw(corners, count, 0, 0);
	}

	RenderPipeline like(RenderPipeline minecrafts) {
		var builder = RenderPipeline.builder(Pipelines.everythingOf(minecrafts))
				.withLocation(
						Identifier.fromNamespaceAndPath("damascium", minecrafts.getLocation().getPath() + (isCube ? "_cubes" : "_swarm")))
				.withVertexShader(SHADER).withFragmentShader(SHADER).withVertexBinding(0, ENTRY)
				.withPrimitiveTopology(PrimitiveTopology.TRIANGLES).withCull(false);
		return (isCube ? builder.withShaderDefine("CUBE") : builder).build();
	}
}
