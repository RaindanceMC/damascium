package de.raindancer118.damascium.lod;

import com.mojang.blaze3d.platform.GlStateManager;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiTerrainRenderPass;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.objects.IDhApiTerrainBufferContainer;
import com.seibel.distanthorizons.api.objects.math.DhApiVec3f;
import com.seibel.distanthorizons.api.objects.util.IDhApiReadOnlyList;
import com.seibel.distanthorizons.core.render.RenderParam;
import de.raindancer118.damascium.Toggles;
import de.raindancer118.damascium.lod.LodDraw.Range;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.compat.dh.DHCompat;
import net.irisshaders.iris.compat.dh.DHCompatInternal;
import net.irisshaders.iris.compat.dh.IrisLodRenderProgram;
import net.irisshaders.iris.pipeline.WorldRenderingPipeline;
import net.irisshaders.iris.shadows.ShadowRenderingState;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL30C;

/**
 * Draws LODs with a shader pack. Where the pack's shader could be split, distant sections only record their faces, and {@link #light} later
 * runs the pack's lighting for the pixels that vanilla terrain left visible.
 */
public final class IrisLods {
	/** Far above what packs can use, so nothing of theirs has to be put back. */
	private static final int RECORD_UNIT = 70;
	private static final int DEPTH_UNIT = 71;
	private static final int VANILLA_UNIT = 72;
	private static final int[] NOTHING = new int[4];
	/** Iris fades by a camera that bobs a little around the real one. */
	private static final double BOBBING = 2;

	private static final DhApiVec3f OFFSET = new DhApiVec3f();

	private static int record;
	private static int recordBuffer;
	private static int recordDepth;
	private static int width;
	private static int height;
	private static int lightBuffer;
	private static int emptyVao;
	private static IrisLodRenderProgram configured;

	private static IrisLodRenderProgram pending;
	private static int target;

	private IrisLods() {}

	private static DHCompatInternal compat() {
		return (DHCompatInternal) Iris.getPipelineManager().getPipeline().map(WorldRenderingPipeline::getDHCompat)
				.map(DHCompat::getInstance)
				.orElse(DHCompatInternal.SHADERLESS);
	}

	static boolean takesOver() {
		return compat().shouldOverride;
	}

	static boolean draw(RenderParam param, EDhApiTerrainRenderPass pass,
			IDhApiReadOnlyList<? extends IDhApiTerrainBufferContainer> sections) {
		if (ShadowRenderingState.areShadowsCurrentlyBeingRendered()) {
			return false;
		}
		var compat = compat();
		boolean transparent = pass == EDhApiTerrainRenderPass.TRANSPARENT;
		var program = transparent ? compat.getTranslucentShader() : compat.getSolidShader();
		var parts = ((SplitProgram) program).damascium$parts();
		boolean flat = parts.keepsPositions();
		com.seibel.distanthorizons.common.render.openGl.GlDhMetaRenderer_neoforge.INSTANCE.shaderProgramForThisFrame.bind();
		program.bind();
		// Iris turns this off for water, and DH turns it back on right after the event we are called from
		GL30C.glEnable(GL30C.GL_CULL_FACE);
		if (transparent || !Toggles.lodDeferred || parts.light() == null || compat.getStoredDepthTex() <= 0) {
			LodDraw.sections(param, pass, sections, flat, Range.ALL, 0, 0, offsets(program));
			return true;
		}

		double far = Minecraft.getInstance().options.getEffectiveRenderDistance() * 16;
		double hidden = far * parts.hiddenUntil() - BOBBING;
		double solid = far * parts.solidFrom() + BOBBING;

		var framebuffer = compat.getSolidFB();
		prepareRecord(compat.getStoredDepthTex());
		GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, recordBuffer);
		if (pending == null) {
			GL30C.glClearBufferuiv(GL30C.GL_COLOR, 0, NOTHING);
		}
		fill(parts.fading(), program);
		parts.fading().bind();
		boolean recorded = LodDraw.sections(param, pass, sections, flat, Range.NEAR, hidden, solid, offsets(parts.fading()));
		fill(parts.geometry(), program);
		parts.geometry().bind();
		recorded |= LodDraw.sections(param, pass, sections, flat, Range.FAR, hidden, solid, offsets(parts.geometry()));
		framebuffer.bind();
		program.bind();
		if (recorded) {
			pending = program;
			target = framebuffer.getColorAttachment(0);
			if (!parts.waits()) {
				light();
			}
		}
		return true;
	}

	private static LodDraw.ModelOffset offsets(IrisLodRenderProgram program) {
		return (x, y, z) -> {
			OFFSET.x = x;
			OFFSET.y = y;
			OFFSET.z = z;
			program.setModelPos(OFFSET);
		};
	}

	private static void fill(IrisLodRenderProgram program, IrisLodRenderProgram like) {
		var uniforms = ((SplitProgram) like).damascium$uniforms();
		program.fillUniformData(uniforms.projection(), uniforms.modelView(), uniforms.worldYOffset(), uniforms.partialTicks());
	}

	/** Lights what has been recorded this frame. Does nothing if that has happened already. */
	public static void light() {
		if (pending == null) {
			return;
		}
		var recorded = pending;
		pending = null;
		var light = ((SplitProgram) recorded).damascium$parts().light();
		int previousBuffer = GL30C.glGetInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING);
		int previousRead = GL30C.glGetInteger(GL30C.GL_READ_FRAMEBUFFER_BINDING);
		int previousVao = GL30C.glGetInteger(GL30C.GL_VERTEX_ARRAY_BINDING);
		int previousProgram = GL30C.glGetInteger(GL30C.GL_CURRENT_PROGRAM);
		boolean blend = GL30C.glIsEnabled(GL30C.GL_BLEND);
		boolean depthTest = GL30C.glIsEnabled(GL30C.GL_DEPTH_TEST);
		boolean cull = GL30C.glIsEnabled(GL30C.GL_CULL_FACE);

		if (lightBuffer == 0) {
			lightBuffer = GL30C.glGenFramebuffers();
			emptyVao = GL30C.glGenVertexArrays();
		}
		GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, lightBuffer);
		GL30C.glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0, GL30C.GL_TEXTURE_2D, target, 0);
		light.bind();
		fill(light, recorded);
		configure(light);
		int active = GlStateManager._getActiveTexture();
		bind(RECORD_UNIT, record);
		bind(DEPTH_UNIT, recordDepth);
		bind(VANILLA_UNIT, Minecraft.getInstance().getMainRenderTarget().getDepthTextureId());
		GL30C.glActiveTexture(active);
		GL30C.glDisable(GL30C.GL_BLEND);
		GL30C.glDisable(GL30C.GL_DEPTH_TEST);
		GL30C.glDisable(GL30C.GL_CULL_FACE);
		GL30C.glBindVertexArray(emptyVao);
		GL30C.glDrawArrays(GL30C.GL_TRIANGLES, 0, 3);
		// A texture stays in memory for as long as it is attached somewhere
		GL30C.glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0, GL30C.GL_TEXTURE_2D, 0, 0);

		light.unbind();
		set(GL30C.GL_BLEND, blend);
		set(GL30C.GL_DEPTH_TEST, depthTest);
		set(GL30C.GL_CULL_FACE, cull);
		GL30C.glBindVertexArray(previousVao);
		GL30C.glUseProgram(previousProgram);
		GlStateManager._glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, previousBuffer);
		GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, previousRead);
	}

	private static void set(int capability, boolean on) {
		if (on) {
			GL30C.glEnable(capability);
		} else {
			GL30C.glDisable(capability);
		}
	}

	private static void bind(int unit, int texture) {
		GL30C.glActiveTexture(GL30C.GL_TEXTURE0 + unit);
		GL30C.glBindTexture(GL30C.GL_TEXTURE_2D, texture);
	}

	private static void configure(IrisLodRenderProgram light) {
		if (configured == light) {
			return;
		}
		configured = light;
		GL30C.glUniform1i(light.tryGetUniformLocation2("damascium_record"), RECORD_UNIT);
		GL30C.glUniform1i(light.tryGetUniformLocation2("damascium_depth"), DEPTH_UNIT);
		GL30C.glUniform1i(light.tryGetUniformLocation2("damascium_vanilla"), VANILLA_UNIT);
	}

	private static void prepareRecord(int depth) {
		var main = Minecraft.getInstance().getMainRenderTarget();
		if (record != 0 && width == main.width && height == main.height && recordDepth == depth) {
			return;
		}
		if (recordBuffer == 0) {
			recordBuffer = GL30C.glGenFramebuffers();
		}
		if (record != 0) {
			GL30C.glDeleteTextures(record);
		}
		width = main.width;
		height = main.height;
		recordDepth = depth;
		record = GL30C.glGenTextures();
		int active = GlStateManager._getActiveTexture();
		bind(RECORD_UNIT, record);
		GL30C.glTexImage2D(GL30C.GL_TEXTURE_2D, 0, GL30C.GL_RGBA32UI, width, height, 0, GL30C.GL_RGBA_INTEGER, GL30C.GL_UNSIGNED_INT, 0L);
		GL30C.glTexParameteri(GL30C.GL_TEXTURE_2D, GL30C.GL_TEXTURE_MIN_FILTER, GL30C.GL_NEAREST);
		GL30C.glTexParameteri(GL30C.GL_TEXTURE_2D, GL30C.GL_TEXTURE_MAG_FILTER, GL30C.GL_NEAREST);
		GL30C.glTexParameteri(GL30C.GL_TEXTURE_2D, GL30C.GL_TEXTURE_MAX_LEVEL, 0);
		GL30C.glActiveTexture(active);
		GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, recordBuffer);
		GL30C.glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0, GL30C.GL_TEXTURE_2D, record, 0);
		GL30C.glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, GL30C.GL_DEPTH_ATTACHMENT, GL30C.GL_TEXTURE_2D, depth, 0);
	}
}
