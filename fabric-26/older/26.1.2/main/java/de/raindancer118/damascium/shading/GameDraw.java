package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.*;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.opengl.GlBuffer;
import com.mojang.blaze3d.opengl.GlConst;
import com.mojang.blaze3d.opengl.GlDevice;
import com.mojang.blaze3d.opengl.GlRenderPass;
import com.mojang.blaze3d.opengl.GlRenderPipeline;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import de.raindancer118.damascium.shaders.Matrices;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;

/** Takes a draw of Minecraft apart, so that a pack can do it instead. */
public final class GameDraw {
	/** Whether what is drawn now goes into the picture of the world, and not into one of the others. */
	private static boolean isInPicture;
	/** What the vertices belong to that come next, empty for what is drawn now. */
	private static List<VertexMarks.Run> runs = List.of();

	private GameDraw() {}

	/** What is drawn from now on goes in there. */
	public static void into(GpuTextureView colors) {
		isInPicture = Frame.isDrawing() && colors.texture() == Minecraft.getInstance().getMainRenderTarget().getColorTexture();
	}

	/** The next draw is this mesh. */
	public static void mesh(MeshData mesh) {
		if (Frame.isDrawing()) {
			runs = VertexMarks.byIndex(((Marked) (Object) mesh).damascium$runs(), mesh);
		}
	}

	public static void noMesh() {
		runs = List.of();
	}

	/** An atlas has its pictures now. */
	public static void stitched(TextureAtlas atlas, int width, int height, int levels) {
		AtlasSizes.stitched(GameTextures.id(atlas), width, height, levels);
	}

	/**
	 * Draws with the pack what Minecraft has prepared.
	 *
	 * @param type of the indices, null without any
	 * @return whether Minecraft has nothing left to do
	 */
	public static boolean draw(GlRenderPass pass, int base, int first, int count, VertexFormat.IndexType type, GlRenderPipeline pipeline,
			int instances) {
		var transforms = pass.uniforms.get("DynamicTransforms");
		var projection = pass.uniforms.get("Projection");
		if (!isInPicture || transforms == null || projection == null) {
			return false;
		}
		var info = pipeline.info();
		var shader = GamePipeline.of(info);
		setTexture(pass, "Sampler0", TextureUnits.ALBEDO);
		setTexture(pass, "Sampler1", TextureUnits.OVERLAY);
		setTexture(pass, "Sampler2", TextureUnits.LIGHT);
		bind(Matrices.TRANSFORMS, transforms);
		bind(Matrices.PROJECTION, projection);
		GpuBuffer vertices = pass.vertexBuffers[0];
		if (shader.areClouds()) {
			bind(CloudSource.INFO, pass.uniforms.get("CloudInfo"));
			vertices = pass.uniforms.get("CloudFaces").buffer();
		}
		if (vertices == null) {
			// Another mod draws something that is only in its shader
			return false;
		}
		((GlDevice) RenderSystem.getDevice().backend).vertexArrayCache().bindVertexArray(info.getVertexFormat(),
				(GlBuffer) pass.vertexBuffers[0]);
		if (type != null) {
			GlStateManager._glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, ((GlBuffer) pass.indexBuffer).handle);
		}
		var mesh = new GameMesh(((GlBuffer) vertices).handle, GlConst.toGl(info.getVertexFormatMode()), type == null ? base : first, count,
				type == null ? 0 : GlConst.toGl(type), type == null ? 0 : type.bytes, base, Math.max(1, instances));
		if (Frame.hasDeepBeams() && shader.isBeam()) {
			GlStateManager._depthMask(true);
		}
		boolean isDone = Frame.draw(mesh, runs, shader);
		if (isDone) {
			GameState.forgetProgram();
		} else {
			// A pack that breaks in the middle leaves its own program behind
			GlStateManager._glUseProgram(pipeline.program().getProgramId());
		}
		return isDone;
	}

	private static void setTexture(GlRenderPass pass, String name, int unit) {
		var texture = pass.samplers.get(name);
		if (texture != null) {
			GameState.setTexture(unit, GameState.id(texture.view().texture()), texture.sampler().getId());
		}
	}

	private static void bind(int place, GpuBufferSlice numbers) {
		glBindBufferRange(GL_UNIFORM_BUFFER, place, ((GlBuffer) numbers.buffer()).handle, numbers.offset(), numbers.length());
	}
}
