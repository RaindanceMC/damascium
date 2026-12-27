package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.*;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.pipeline.IndexType;
import com.mojang.renderpearl.backend.opengl.GlBuffer;
import com.mojang.renderpearl.backend.opengl.GlConst;
import com.mojang.renderpearl.backend.opengl.GlRenderPass;
import com.mojang.renderpearl.backend.opengl.GlSampler;
import com.mojang.renderpearl.util.TextureViewAndSampler;
import de.raindancer118.damascium.engine.GlState;
import de.raindancer118.damascium.shaders.Matrices;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.texture.TextureAtlas;

/** Takes a draw of Minecraft apart, so that a pack can do it instead. */
public final class GameDraw {
	/** Whether what is drawn now goes into the picture of the world, and not into one of the others. */
	private static boolean isInPicture;
	/** What Minecraft draws into now, or has drawn into last. */
	private static GlRenderPass pass;
	/** What the vertices of the next draw belong to, empty for what is drawn now. */
	private static List<VertexMarks.Run> runs = List.of();

	private GameDraw() {}

	/** What is drawn from now on goes in there. */
	public static void into(RenderPassDescriptor targets) {
		var pictures = targets.attachments();
		isInPicture = Frame.isPainting() && !pictures.isEmpty() && pictures.getFirst() != null
				&& pictures.getFirst().textureView().texture() == Minecraft.getInstance().gameRenderer.mainRenderTarget().getColorTexture();
	}

	/** Those are drawn in there. */
	public static void in(GlRenderPass next) {
		pass = next;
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
			GlState._depthFunc(ClassicDepth.turned(GlConst.toGl(depth.depthTest())));
			if (depth.depthBiasConstant() != 0 || depth.depthBiasScaleFactor() != 0) {
				GlState._polygonOffset(-depth.depthBiasScaleFactor(), -depth.depthBiasConstant());
			}
		}
	}

	/** An atlas has its pictures now. */
	public static void stitched(TextureAtlas atlas, int width, int height, int levels) {
		AtlasSizes.stitched(GameTextures.id(atlas), width, height, levels);
	}

	/**
	 * Minecraft only sets what differs from its last draw, so it has to know when somebody else has drawn.
	 */
	public static void forget() {
		if (pass == null) {
			return;
		}
		pass.encoder.lastPipeline = null;
		pass.vertexBufferDirty = true;
		pass.indexBufferDirty = pass.indexBuffer != null;
		pass.scissorStateDirty = true;
		for (int i = 0; i < pass.uniforms.size(); i++) {
			if (pass.uniforms.get(i) != null) {
				pass.dirtyUniforms.set(i, true);
				pass.anyUniformDirty = true;
			}
		}
	}

	/**
	 * Draws with the pack what Minecraft has prepared.
	 *
	 * @param type of the indices, null without any
	 * @return whether Minecraft has nothing left to do
	 */
	public static boolean draw(GlRenderPass pass, int base, int first, int count, IndexType type, int instances) {
		var parts = runs;
		runs = List.of();
		var compiled = (Described) (Object) pass.pipeline;
		var pipeline = compiled.damascium$description();
		if (!isInPicture || pipeline == null) {
			return false;
		}
		var transforms = (GpuBufferSlice) uniform(pass, compiled, "DynamicTransforms");
		var projection = (GpuBufferSlice) uniform(pass, compiled, "Projection");
		if (transforms == null || projection == null) {
			return false;
		}
		var shader = GamePipeline.of(pipeline);
		setTexture(pass, compiled, "Sampler0", TextureUnits.ALBEDO);
		setTexture(pass, compiled, "Sampler1", TextureUnits.OVERLAY);
		setTexture(pass, compiled, "Sampler2", TextureUnits.LIGHT);
		bind(Matrices.TRANSFORMS, transforms);
		bind(Matrices.PROJECTION, projection);
		var vertices = pass.vertexBuffers[0];
		if (shader.areClouds()) {
			bind(CloudSource.INFO, (GpuBufferSlice) uniform(pass, compiled, "CloudInfo"));
			vertices = (GpuBufferSlice) uniform(pass, compiled, "CloudFaces");
		}
		if (vertices == null) {
			// Another mod draws something that is only in its shader
			return false;
		}
		// Packs draw into many textures at once, but Minecraft only says for the first one what may be written and how it mixes
		GlState._colorMask(GlState.COLOR_MASK[0]);
		Blending.restore();
		var mesh = new GameMesh(((GlBuffer) vertices.buffer()).handle(), GlConst.toGl(pipeline.getPrimitiveTopology()),
				type == null ? base : first, count, type == null ? 0 : GlConst.toGl(type), type == null ? 0 : type.bytes, base,
				Math.max(1, instances));
		ClassicDepth.on();
		// Every pass has a scissor as large as the window, which would cut off the shadow map
		GlState._disableScissorTest();
		// What belongs to nobody hangs on what was noted down before, and the first part decides whether anything is drawn at all
		var before = VertexMarks.now(0);
		if (!parts.isEmpty()) {
			Submitted.goOn(parts.getFirst());
		}
		int indices = type == null ? 0 : ((GlBuffer) pass.indexBuffer).handle();
		GameVertices.of(shader.getVertexFormat()).bind(vertices, indices);
		var glint = Glint.of(pipeline);
		if (glint != null) {
			Glint.leaveOut(transforms);
		}
		if (Frame.hasDeepBeams() && shader.isBeam()) {
			GlState._depthMask(true);
		}
		boolean isDone = Frame.draw(mesh, parts, shader);
		if (isDone && glint != null && !Frame.isShadow() && uniform(pass, compiled, "GlintSampler") instanceof TextureViewAndSampler) {
			setTexture(pass, compiled, "GlintSampler", TextureUnits.ALBEDO);
			bind(Matrices.TRANSFORMS, transforms);
			GameVertices.of(glint.getVertexFormat()).bind(vertices, indices);
			Glint.mix();
			Frame.draw(mesh, parts, glint);
		}
		Submitted.goOn(before);
		forget();
		return isDone;
	}

	private static Object uniform(GlRenderPass pass, Described compiled, String name) {
		int place = compiled.damascium$places().getOrDefault(name, -1);
		return place < 0 ? null : pass.uniforms.get(place);
	}

	private static void setTexture(GlRenderPass pass, Described compiled, String name, int unit) {
		if (uniform(pass, compiled, name) instanceof TextureViewAndSampler texture) {
			GameState.setTexture(unit, GameState.id(texture.view().texture()), ((GlSampler) texture.sampler()).getId());
		}
	}

	private static void bind(int place, GpuBufferSlice numbers) {
		glBindBufferRange(GL_UNIFORM_BUFFER, place, ((GlBuffer) numbers.buffer()).handle(), numbers.offset(), numbers.length());
	}
}
