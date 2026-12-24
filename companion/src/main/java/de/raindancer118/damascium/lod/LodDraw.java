package de.raindancer118.damascium.lod;

import com.seibel.distanthorizons.api.enums.rendering.EDhApiTerrainRenderPass;
import com.seibel.distanthorizons.api.interfaces.override.rendering.IDhApiShaderProgram;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.objects.IDhApiTerrainBufferContainer;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeBufferRenderEvent;
import com.seibel.distanthorizons.api.objects.util.IDhApiReadOnlyList;
import com.seibel.distanthorizons.common.render.openGl.GlDhMetaRenderer_neoforge;
import com.seibel.distanthorizons.common.render.openGl.glObject.buffer.GLVertexBuffer;
import com.seibel.distanthorizons.common.render.openGl.terrain.GlDhTerrainShaderProgram_neoforge;
import com.seibel.distanthorizons.core.config.Config;
import com.seibel.distanthorizons.core.render.RenderParam;
import com.seibel.distanthorizons.core.util.math.DhVec3f;
import com.seibel.distanthorizons.coreapi.DependencyInjection.ApiEventInjector;
import de.raindancer118.damascium.Damascium;
import de.raindancer118.damascium.Toggles;
import org.lwjgl.opengl.GL11C;

/** Stands in for DH's loop over LOD sections: same buffers in the same order, minus the faces that point away. */
public final class LodDraw {
	enum Range { ALL, NEAR, FAR }

	interface ModelOffset {
		void set(float x, float y, float z);
	}

	private static int[] runs = new int[64];

	private LodDraw() {}

	/** @return false if DH has to draw this pass itself */
	public static boolean draw(RenderParam param, EDhApiTerrainRenderPass pass,
			IDhApiReadOnlyList<? extends IDhApiTerrainBufferContainer> sections) {
		var debugging = Config.Client.Advanced.Debugging.renderWireframe.get()
				|| Config.Client.Advanced.Debugging.DebugWireframe.enableRendering.get();
		if (!Toggles.lodCulling || debugging || someoneElseListens()) {
			return false;
		}
		if (Damascium.IRIS && IrisLods.takesOver()) {
			return IrisLods.draw(param, pass, sections);
		}
		if (!(GlDhMetaRenderer_neoforge.INSTANCE.shaderProgramForThisFrame instanceof GlDhTerrainShaderProgram_neoforge program)) {
			return false;
		}
		float curve = Config.Client.Advanced.Graphics.Experimental.earthCurveRatio.get();
		program.bind();
		var offset = new DhVec3f();
		sections(param, pass, sections, curve >= -1 && curve <= 1, Range.ALL, 0, 0, (x, y, z) -> {
			offset.x = x;
			offset.y = y;
			offset.z = z;
			program.setModelOffsetPos(offset);
		});
		return true;
	}

	/** Other mods may set uniforms per section, so they get DH's own loop. Iris is served by {@link IrisLods}. */
	private static boolean someoneElseListens() {
		for (var listener : ApiEventInjector.INSTANCE.getAll(DhApiBeforeBufferRenderEvent.class)) {
			if (!listener.getClass().getName().startsWith("net.irisshaders.")) {
				return true;
			}
		}
		return false;
	}

	/**
	 * @param flat LODs are drawn where their vertices say, so direction groups can be culled
	 * @param hidden distance in blocks up to which nothing would show, so near sections within it are left out
	 * @param solid distance in blocks that separates near from far sections
	 * @return whether anything was drawn
	 */
	static boolean sections(RenderParam param, EDhApiTerrainRenderPass pass,
			IDhApiReadOnlyList<? extends IDhApiTerrainBufferContainer> sections,
			boolean flat, Range range, double hidden, double solid, ModelOffset offset) {
		boolean cull = flat && GL11C.glIsEnabled(GL11C.GL_CULL_FACE);
		var program = GlDhMetaRenderer_neoforge.INSTANCE.shaderProgramForThisFrame;
		var camera = param.exactCameraPosition;
		boolean transparent = pass == EDhApiTerrainRenderPass.TRANSPARENT;
		boolean drawn = false;
		for (int i = 0, size = sections.size(); i < size; i++) {
			// near to far, except that blending needs far to near
			var section = sections.get(transparent ? size - 1 - i : i);
			var buffers = transparent ? section.getVboTransparentWrappers()
					: pass == EDhApiTerrainRenderPass.OPAQUE_WITHOUT_SSAO ? section.getVboWithoutSsaoWrappers()
							: section.getVboOpaqueWrappers();
			var corner = section.getMinCornerBlockPos();
			double x = camera.x - corner.x;
			double y = camera.y - corner.y;
			double z = camera.z - corner.z;
			boolean placed = false;
			for (var wrapper : buffers) {
				if (!(wrapper instanceof GLVertexBuffer buffer)) {
					continue;
				}
				var faces = ((LodBuffer) buffer).damascium$faces();
				if (range != Range.ALL && (faces == null || faces.nearest(x, y, z) < solid) != (range == Range.NEAR)) {
					continue;
				}
				if (range == Range.NEAR && faces != null && faces.farthest(x, y, z) < hidden) {
					continue;
				}
				int count = 1;
				if (cull && faces != null) {
					if (runs.length < faces.groups() * 2) {
						runs = new int[faces.groups() * 2];
					}
					count = faces.visibleRuns(x, y, z, runs);
				} else {
					runs[0] = 0;
					runs[1] = buffer.getVertexCount() / 4;
				}
				if (count == 0 || buffer.getVertexCount() == 0) {
					continue;
				}
				if (!placed) {
					offset.set((float) -x, (float) -y, (float) -z);
					placed = true;
				}
				draw(buffer, count, program);
				drawn = true;
			}
		}
		return drawn;
	}

	private static void draw(GLVertexBuffer buffer, int count,
			IDhApiShaderProgram program) {
		var indices = buffer.getQuadIBO();
		// DH deletes buffers on other threads, and drawing a deleted one crashes the driver
		long bufferLock = buffer.renderStampLock.readLock();
		long indexLock = indices.renderStampLock.readLock();
		try {
			if (buffer.getId() == 0 || indices.getId() == 0) {
				return;
			}
			buffer.bind();
			indices.bind();
			program.bindVertexBuffer(buffer.getId());
			int type = indices.getGlType();
			long quadBytes = 6L * (type == GL11C.GL_UNSIGNED_INT ? 4 : type == GL11C.GL_UNSIGNED_SHORT ? 2 : 1);
			for (int run = 0; run < count; run++) {
				GL11C.glDrawElements(GL11C.GL_TRIANGLES, runs[run * 2 + 1] * 6, type, runs[run * 2] * quadBytes);
			}
			buffer.unbind();
			indices.unbind();
		} finally {
			buffer.renderStampLock.unlock(bufferLock);
			indices.renderStampLock.unlock(indexLock);
		}
	}
}
