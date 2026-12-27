package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import de.raindancer118.damascium.Game;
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
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.opengl.GL33C;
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
	/** Only for the names, {@link #connect} says where they are and what they are. */
	private static final VertexFormat ENTRY = entry("Before", "Color", "Now", "Look", "Picture", "Sizes", "AnglesBefore", "AnglesNow");
	private static final Map<RenderPipeline, RenderPipeline> PICTURES = new IdentityHashMap<>();
	private static final Map<RenderPipeline, RenderPipeline> CUBES = new IdentityHashMap<>();
	private static final Vector4f WHITE = new Vector4f(1);

	private final boolean isCube;
	private final int corners;
	private GpuBuffer entries;
	private int room;
	private int count;
	private GpuBufferSlice transform;
	/** Ours, because all of it are attributes of whole instances. */
	private int attributes;
	/** What they read. */
	private GpuBuffer connected;
	private boolean isOutdated;
	/** For shader packs, which know nothing of instances. Null as long as there was none. */
	private FrameMemory forPacks;
	/** Four corners for each side in this picture, null without a pack. */
	private GpuBuffer written;

	/** @param isCube whether they are little blocks instead of pictures */
	public SwarmPainter(boolean isCube) {
		this.isCube = isCube;
		corners = isCube ? 36 : 6;
	}

	private static VertexFormat entry(String... names) {
		var builder = VertexFormat.builder();
		for (var name : names) {
			// Only the name counts, but Minecraft knows the places of nothing but its own kinds
			builder.add(name, VertexFormatElement.COLOR);
		}
		return builder.build();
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
		isOutdated |= isNew;
		written = null;
		if (count == 0) {
			return;
		}
		if (PackSource.isOn()) {
			write(memory, count, x, y, z, partialTick);
			return;
		}
		if (isOutdated || entries == null) {
			isOutdated = false;
			upload(memory, count);
		}
		// Nobody else reads the matrix for textures here
		transform = RenderSystem.getDynamicUniforms().writeTransform(new Matrix4f(RenderSystem.getModelViewMatrixCopy()), WHITE,
				new Vector3f(x, y, z), new Matrix4f().m00(partialTick));
	}

	private void write(long memory, int count, float x, float y, float z, float partialTick) {
		if (forPacks == null) {
			forPacks = new FrameMemory("Damascium swarm of a pack", GpuBuffer.USAGE_VERTEX);
		}
		forPacks.endFrame();
		var view = new Matrix4f(RenderSystem.getModelViewMatrixCopy());
		written = forPacks.next(quads() * 4 * SwarmCorners.BYTES);
		try (var mapped = Game.map(written)) {
			SwarmCorners.write(memory, count, isCube, view, x, y, z, partialTick, MemoryUtil.memAddress(mapped.data()));
		}
		transform = RenderSystem.getDynamicUniforms().writeTransform(view, WHITE, new Vector3f(), new Matrix4f());
	}

	private int quads() {
		return isCube ? 6 * count : count;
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
		if (written != null) {
			begin(pass, minecrafts, texture, sampler);
			var order = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
			int indices = 6 * quads();
			pass.setVertexBuffer(0, written);
			pass.setIndexBuffer(order.getBuffer(indices), order.type());
			pass.drawIndexed(0, 0, indices, 1);
			return;
		}
		var pipeline = (isCube ? CUBES : PICTURES).computeIfAbsent(minecrafts, this::like);
		if (DirectDraws.uniforms(pipeline) == null) {
			return;
		}
		begin(pass, pipeline, texture, sampler);
		// Nothing at all, see DirectDraws. The buffer is there for Minecraft's checks
		pass.setVertexBuffer(0, entries);
		pass.draw(0, 0);
		connect();
		GL31C.glDrawArraysInstanced(GL11C.GL_TRIANGLES, 0, corners, count);
	}

	private void begin(RenderPass pass, RenderPipeline pipeline, GpuTextureView texture, GpuSampler sampler) {
		pass.setPipeline(pipeline);
		RenderSystem.bindDefaultUniforms(pass);
		pass.setUniform("DynamicTransforms", transform);
		pass.bindTexture("Sampler2", Minecraft.getInstance().gameRenderer.lightmap(),
				RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
		pass.bindTexture("Sampler0", texture, sampler);
	}

	private void connect() {
		if (attributes == 0) {
			attributes = GlStateManager._glGenVertexArrays();
		}
		GlStateManager._glBindVertexArray(attributes);
		if (connected == entries) {
			return;
		}
		connected = entries;
		GL15C.glBindBuffer(GL15C.GL_ARRAY_BUFFER, DirectDraws.handle(entries));
		GL20C.glVertexAttribPointer(0, 3, GL11C.GL_FLOAT, false, BYTES, 0);
		GL20C.glVertexAttribPointer(1, 4, GL11C.GL_UNSIGNED_BYTE, true, BYTES, 12);
		GL20C.glVertexAttribPointer(2, 3, GL11C.GL_FLOAT, false, BYTES, 16);
		GL30C.glVertexAttribIPointer(3, 4, GL11C.GL_UNSIGNED_BYTE, BYTES, 28);
		GL20C.glVertexAttribPointer(4, 4, GL11C.GL_UNSIGNED_SHORT, true, BYTES, 32);
		GL20C.glVertexAttribPointer(5, 4, GL11C.GL_UNSIGNED_SHORT, true, BYTES, 40);
		GL20C.glVertexAttribPointer(6, 3, GL11C.GL_UNSIGNED_SHORT, true, BYTES, 48);
		GL20C.glVertexAttribPointer(7, 3, GL11C.GL_UNSIGNED_SHORT, true, BYTES, 54);
		for (int i = 0; i < 8; i++) {
			GL20C.glEnableVertexAttribArray(i);
			GL33C.glVertexAttribDivisor(i, 1);
		}
	}

	RenderPipeline like(RenderPipeline minecrafts) {
		var builder = PipelineCopy.from(minecrafts)
				.withLocation(
						Identifier.fromNamespaceAndPath("damascium", minecrafts.getLocation().getPath() + (isCube ? "_cubes" : "_swarm")))
				.withVertexShader(SHADER).withFragmentShader(SHADER)
				.withVertexFormat(ENTRY, PrimitiveTopology.TRIANGLES).withCull(false);
		return (isCube ? builder.withShaderDefine("CUBE") : builder).build();
	}
}
