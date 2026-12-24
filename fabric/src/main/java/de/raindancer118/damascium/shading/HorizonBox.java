package de.raindancer118.damascium.shading;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;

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

	/** Null until the first picture. */
	private VertexBuffer buffer;
	/** The one that the buffer was built for. */
	private int radius;

	void draw(Matrix4f view, Matrix4f projection) {
		var level = Minecraft.getInstance().level;
		if (level.effects().skyType() != DimensionSpecialEffects.SkyType.NORMAL && !level.dimensionType().hasSkyLight()) {
			return;
		}
		int wanted = Math.min(LARGEST_RADIUS, Minecraft.getInstance().options.getEffectiveRenderDistance() * 16);
		if (radius != wanted) {
			radius = wanted;
			build();
		}
		var fog = RenderSystem.getShaderFogColor();
		RenderSystem.depthMask(false);
		RenderSystem.setShaderColor(fog[0], fog[1], fog[2], fog[3]);
		buffer.bind();
		buffer.drawWithShader(view, projection, GameRenderer.getPositionShader());
		VertexBuffer.unbind();
		RenderSystem.setShaderColor(1, 1, 1, 1);
		RenderSystem.depthMask(true);
	}

	private void build() {
		delete();
		var builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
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
		buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
		buffer.bind();
		buffer.upload(builder.buildOrThrow());
		VertexBuffer.unbind();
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
