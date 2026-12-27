package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.vertex.QuadInstance;
import de.raindancer118.damascium.Version;
import net.minecraft.client.renderer.block.BlockModelLighter;
import net.neoforged.neoforge.client.model.ao.EnhancedBlockModelLighter;

/** NeoForge's own light for quads that are no sides. It looks at where they really point and what is around each corner. */
final class SlantedLight {
	private final BlockModelLighter lighter = new EnhancedBlockModelLighter();
	private final QuadInstance look = new QuadInstance();

	/** There is another block now. */
	void begin() {
		lighter.reset();
	}

	void flat(PackedQuad quad, BlockLight at, int light) {
		lighter.prepareQuadFlat(at.region, at.traits.state, at.pos, light, quad.quad, look);
		take(at.shades);
	}

	void smooth(PackedQuad quad, BlockLight at) {
		lighter.prepareQuadAmbientOcclusion(at.region, at.traits.state, at.pos, quad.quad, look);
		take(at.shades);
	}

	private void take(QuadShading shades) {
		for (int i = 0; i < 4; i++) {
			// Older versions keep the shade in the colour, and one of the two is always white
			int color = Version.color(look, i);
			shades.set(i, (color >>> 24) * (color & 0xFF) / 255, look.getLightCoords(i));
		}
	}
}
