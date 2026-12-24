package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.*;

import com.mojang.blaze3d.systems.RenderSystem;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiTerrainRenderPass;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.IDhApiTerrainRenderer;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.objects.IDhApiTerrainBufferContainer;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.objects.IDhApiVertexBufferWrapper;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiRenderParam;
import com.seibel.distanthorizons.api.objects.util.IDhApiReadOnlyList;
import de.raindancer118.damascium.engine.FarTerrain;
import java.util.function.IntSupplier;

/** Draws the sections that Distant Horizons picks for a picture with {@link FarTerrain} and the programs of the pack. */
final class DistantRenderer implements IDhApiTerrainRenderer {
	private static FarTerrain terrain;

	/** Stays for as long as the game runs, another pack finds everything in its place. Only on the render thread. */
	static FarTerrain terrain() {
		if (terrain == null) {
			terrain = new FarTerrain();
		}
		return terrain;
	}

	/** Before the first picture with these programs. */
	static void start(DistantTerrain programs) {
		if (FarTerrain.isPossible() && programs.terrain != null) {
			terrain().restart(programs.terrain.variant.handle().shader.reshapes());
		}
	}

	@Override
	public void render(DhApiRenderParam values, EDhApiTerrainRenderPass pass,
			IDhApiReadOnlyList<? extends IDhApiTerrainBufferContainer> sections) {
		var part = DistantHorizons.part();
		if (part == null || pass == EDhApiTerrainRenderPass.OPAQUE_WITHOUT_SSAO) {
			// Packs shade everything alike, so these come with the others
			return;
		}
		boolean isOpaque = pass == EDhApiTerrainRenderPass.OPAQUE;
		list(sections, isOpaque);
		RenderSystem.enableDepthTest();
		RenderSystem.depthFunc(GL_LEQUAL);
		if (isOpaque) {
			RenderSystem.disableBlend();
		} else {
			RenderSystem.enableBlend();
			RenderSystem.blendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
		}
		var current = DistantHorizons.current();
		var world = current.pipeline.world;
		IntSupplier bind = () -> {
			RenderSystem.enableCull();
			DistantHorizons.use(part);
			return part.id();
		};
		if (part == current.terrain) {
			terrain().drawVisible(bind, world.view, world.distance.projection, world.camera(), current.depth(), current.pipeline.width(),
					current.pipeline.height());
		} else if (current.isShadow()) {
			terrain().drawAll(bind, world.shadowView, world.shadowProjection, world.camera());
		} else {
			terrain().drawAll(bind, world.view, world.distance.projection, world.camera());
		}
	}

	/** Opaque ones come from near to far, what blends has to go the other way. */
	private static void list(IDhApiReadOnlyList<? extends IDhApiTerrainBufferContainer> sections, boolean isOpaque) {
		terrain().beginList();
		int count = sections == null ? 0 : sections.size();
		for (int i = 0; i < count; i++) {
			var section = sections.get(isOpaque ? i : count - 1 - i);
			if (section == null) {
				continue;
			}
			if (isOpaque) {
				list(section, section.getVboOpaqueWrappers());
				list(section, section.getVboWithoutSsaoWrappers());
			} else {
				list(section, section.getVboTransparentWrappers());
			}
		}
	}

	private static void list(IDhApiTerrainBufferContainer section, IDhApiVertexBufferWrapper[] buffers) {
		var corner = section.getMinCornerBlockPos();
		for (var buffer : buffers) {
			if (buffer instanceof DistantMesh mesh && mesh.mesh() != null) {
				terrain().list(mesh.mesh(), corner.x, corner.y, corner.z);
			}
		}
	}
}
