package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.*;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.pipeline.IndexType;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.backend.opengl.GlBuffer;
import com.mojang.renderpearl.backend.opengl.GlCommandEncoder;
import com.mojang.renderpearl.backend.opengl.GlConst;
import com.mojang.renderpearl.backend.opengl.GlDevice;
import com.mojang.renderpearl.backend.opengl.GlRenderPass;
import com.mojang.renderpearl.backend.opengl.GlRenderPipeline;
import com.mojang.renderpearl.backend.opengl.GlStateManager;
import de.raindancer118.damascium.shaders.Matrices;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.texture.TextureAtlas;

/** Takes a draw of Minecraft apart, so that a pack can do it instead. */
public final class GameDraw {
	/** Whether what is drawn now goes into the picture of the world, and not into one of the others. */
	private static boolean isInPicture;
	/** What the vertices of the next draw belong to, empty for what is drawn now. */
	private static List<VertexMarks.Run> runs = List.of();

	private GameDraw() {}

	/** What is drawn from now on goes in there. */
	public static void into(RenderPassDescriptor targets) {
		var colors = targets.colorAttachments();
		isInPicture = Frame.isPainting() && !colors.isEmpty() && colors.getFirst() != null
				&& colors.getFirst().textureView().texture() == Minecraft.getInstance().gameRenderer.mainRenderTarget().getColorTexture();
	}

	/** The next draw is this one. */
	public static void next(StagedVertexBuffer.Draw draw) {
		runs = Frame.isPainting() ? ((Marked) draw).damascium$runs() : List.of();
	}

	/** Minecraft has just set up its own pipeline. In the picture of a pack the depth has to be turned around for that. */
	public static void setUp(RenderPipeline pipeline) {
		if (!Frame.isPainting()) {
			return;
		}
		if (!isInPicture) {
			ClassicDepth.off();
			return;
		}
		ClassicDepth.turned();
		var depth = pipeline.getDepthStencilState();
		if (depth != null) {
			GlStateManager._depthFunc(ClassicDepth.turned(GlConst.toGl(depth.depthTest())));
			if (depth.depthBiasConstant() != 0 || depth.depthBiasScaleFactor() != 0) {
				GlStateManager._polygonOffset(-depth.depthBiasScaleFactor(), -depth.depthBiasConstant());
			}
		}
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
	public static boolean draw(GlRenderPass pass, int base, int first, int count, IndexType type, GlRenderPipeline pipeline,
			int instances) {
		var parts = runs;
		runs = List.of();
		var transforms = pass.uniforms.get("DynamicTransforms");
		var projection = pass.uniforms.get("Projection");
		if (!isInPicture || transforms == null || projection == null) {
			return false;
		}
		var shader = GamePipeline.of(pipeline.info());
		setTexture(pass, "Sampler0", TextureUnits.ALBEDO);
		setTexture(pass, "Sampler1", TextureUnits.OVERLAY);
		setTexture(pass, "Sampler2", TextureUnits.LIGHT);
		bind(Matrices.TRANSFORMS, transforms);
		bind(Matrices.PROJECTION, projection);
		var vertices = pass.vertexBuffers[0];
		if (shader.areClouds()) {
			bind(CloudSource.INFO, pass.uniforms.get("CloudInfo"));
			vertices = pass.uniforms.get("CloudFaces");
		}
		if (vertices == null) {
			// Another mod draws something that is only in its shader
			return false;
		}
		// Packs draw into many textures at once, but Minecraft only says for the first one what may be written and how it mixes
		GlStateManager._colorMask(GlStateManager.COLOR_MASK[0]);
		Blending.restore();
		if (type != null) {
			GlStateManager._glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, ((GlBuffer) pass.indexBuffer).handle());
		}
		var mesh = new GameMesh(((GlBuffer) vertices.buffer()).handle(), GlConst.toGl(pipeline.info().getPrimitiveTopology()),
				type == null ? base : first, count, type == null ? 0 : GlConst.toGl(type), type == null ? 0 : type.bytes, base,
				Math.max(1, instances));
		ClassicDepth.on();
		// Every pass has a scissor as large as the window, which would cut off the shadow map
		GlStateManager._disableScissorTest();
		// What belongs to nobody hangs on what was noted down before, and the first part decides whether anything is drawn at all
		var before = VertexMarks.now(0);
		if (!parts.isEmpty()) {
			Submitted.goOn(parts.getFirst());
		}
		if (Frame.hasDeepBeams() && shader.isBeam()) {
			GlStateManager._depthMask(true);
		}
		boolean isDone = Frame.draw(mesh, parts, shader);
		Submitted.goOn(before);
		if (isDone) {
			forget();
		} else {
			// A pack that breaks in the middle leaves its own program behind
			GlStateManager._glUseProgram(pipeline.program().getProgramId());
			setUp(pipeline.info());
		}
		return isDone;
	}

	/** Minecraft only sets what differs from its last draw. */
	public static void forget() {
		var encoder = (GlCommandEncoder) ((GlDevice) RenderSystem.getDevice().backend).createCommandEncoder();
		encoder.lastProgram = null;
		encoder.lastPipeline = null;
		encoder.lastVertexArray = null;
	}

	private static void setTexture(GlRenderPass pass, String name, int unit) {
		var texture = pass.samplers.get(name);
		if (texture != null) {
			GameState.setTexture(unit, GameState.id(texture.view().texture()), texture.sampler().getId());
		}
	}

	private static void bind(int place, GpuBufferSlice numbers) {
		glBindBufferRange(GL_UNIFORM_BUFFER, place, ((GlBuffer) numbers.buffer()).handle(), numbers.offset(), numbers.length());
	}
}
