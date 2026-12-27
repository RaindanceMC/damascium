package de.raindancer118.damascium.shading;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import de.raindancer118.damascium.engine.PipelineCopy;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.dimension.DimensionType;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * A box around the player in the color of the fog. Minecraft only clears its picture with that color, but a pack wants to paint the whole
 * sky with its own program.
 *
 * <p>The shape is that of Iris (HorizonRenderer, LGPL-3.0, https://github.com/IrisShaders/Iris).
 */
final class HorizonBox {
	// In blocks: how far the top and the bottom are away, how far they go to each side, and in tiles of which size
	private static final float HEIGHT = 16;
	private static final int PLANE = 384;
	private static final int TILE = 64;
	private static final int LARGEST_RADIUS = 256;
	private static final int WALLS = 8;

	private static final RenderPipeline PIPELINE = PipelineCopy.from(RenderPipelines.SKY)
			.withLocation(Identifier.fromNamespaceAndPath("damascium", "horizon_box"))
			.withVertexFormat(DefaultVertexFormat.POSITION, VertexFormat.Mode.QUADS).build();

	/** Null until the first picture. */
	private GpuBuffer buffer;
	private int indices;
	/** The one that the buffer was built for. */
	private int radius;

	void draw() {
		var game = Minecraft.getInstance();
		if (game.level.dimensionType().skybox() != DimensionType.Skybox.OVERWORLD && !Skies.hasLight(game.level)) {
			return;
		}
		int wanted = Math.min(LARGEST_RADIUS, game.options.getEffectiveRenderDistance() * 16);
		if (radius != wanted) {
			radius = wanted;
			build();
		}
		var fog = GameState.getShaderFogColor();
		var transforms = RenderSystem.getDynamicUniforms().writeTransform(RenderSystem.getModelViewMatrix(),
				new Vector4f(fog[0], fog[1], fog[2], fog[3]), new Vector3f(), new Matrix4f());
		var target = game.getMainRenderTarget();
		var corners = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS);
		var numbers = corners.getBuffer(indices);
		try (var pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Damascium horizon",
				target.getColorTextureView(), OptionalInt.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
			pass.setPipeline(PIPELINE);
			RenderSystem.bindDefaultUniforms(pass);
			pass.setUniform("DynamicTransforms", transforms);
			pass.setVertexBuffer(0, buffer);
			pass.setIndexBuffer(numbers, corners.type());
			pass.drawIndexed(0, 0, indices, 1);
		}
	}

	private void build() {
		delete();
		try (var memory = new ByteBufferBuilder(DefaultVertexFormat.POSITION.getVertexSize() * 4096)) {
			var builder = new BufferBuilder(memory, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
			for (int i = 0; i < WALLS; i++) {
				wall(builder, i + 0.5, i - 0.5);
			}
			for (int x = -PLANE; x <= PLANE; x += TILE) {
				for (int z = -PLANE; z <= PLANE; z += TILE) {
					builder.addVertex(x + TILE, HEIGHT, z);
					builder.addVertex(x + TILE, HEIGHT, z + TILE);
					builder.addVertex(x, HEIGHT, z + TILE);
					builder.addVertex(x, HEIGHT, z);
					builder.addVertex(x + TILE, -HEIGHT, z);
					builder.addVertex(x, -HEIGHT, z);
					builder.addVertex(x, -HEIGHT, z + TILE);
					builder.addVertex(x + TILE, -HEIGHT, z + TILE);
				}
			}
			try (var mesh = builder.buildOrThrow()) {
				indices = mesh.drawState().indexCount();
				buffer = RenderSystem.getDevice().createBuffer(() -> "Damascium horizon", GpuBuffer.USAGE_VERTEX, mesh.vertexBuffer());
			}
		}
	}

	/**
	 * One of the eight sides, seen from within.
	 * @param from where it begins and ends around the player, in eighths of a turn
	 */
	private void wall(BufferBuilder builder, double from, double to) {
		float x1 = (float) (radius * Math.cos(from * Math.PI / 4));
		float z1 = (float) (radius * Math.sin(from * Math.PI / 4));
		float x2 = (float) (radius * Math.cos(to * Math.PI / 4));
		float z2 = (float) (radius * Math.sin(to * Math.PI / 4));
		builder.addVertex(x1, -HEIGHT, z1);
		builder.addVertex(x1, HEIGHT, z1);
		builder.addVertex(x2, HEIGHT, z2);
		builder.addVertex(x2, -HEIGHT, z2);
	}

	void delete() {
		if (buffer != null) {
			buffer.close();
			buffer = null;
		}
	}
}
