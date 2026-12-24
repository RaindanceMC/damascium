package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.*;

import com.seibel.distanthorizons.api.enums.rendering.EDhApiTerrainRenderPass;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.IDhApiTerrainRenderer;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.objects.IDhApiTerrainBufferContainer;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.objects.IDhApiVertexBufferWrapper;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiRenderParam;
import com.seibel.distanthorizons.api.objects.util.IDhApiReadOnlyList;
import de.raindancer118.damascium.engine.FarTerrain;

/** Draws the sections that Distant Horizons picks for a picture with {@link FarTerrain} and the programs of the pack. */
final class DistantRenderer implements IDhApiTerrainRenderer {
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
		DistantDraws.draw(DistantHorizons.current(), part, isOpaque);
	}

	/** Opaque ones come from near to far, what blends has to go the other way. */
	private static void list(IDhApiReadOnlyList<? extends IDhApiTerrainBufferContainer> sections, boolean isOpaque) {
		FarTerrain.get().beginList();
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
				FarTerrain.get().list(mesh.mesh(), corner.x, corner.y, corner.z);
			}
		}
	}
}
