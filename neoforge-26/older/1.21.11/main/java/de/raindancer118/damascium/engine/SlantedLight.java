package de.raindancer118.damascium.engine;

import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.neoforged.neoforge.client.model.ao.EnhancedAoRenderStorage;
import net.neoforged.neoforge.client.model.quad.BakedNormals;

/** NeoForge's own light for quads that are no sides. It looks at where they really point and what is around each corner. */
final class SlantedLight {
	private EnhancedAoRenderStorage storage;

	/** There is another block now. */
	void begin() {
		storage = null;
	}

	void flat(PackedQuad quad, BlockLight at, int light) {
		var from = quad.quad;
		int normal = BakedNormals.computeQuadNormal(from.position0(), from.position1(), from.position2(), from.position3());
		at.shades.flat(at.region.getShade(BakedNormals.unpackX(normal), BakedNormals.unpackY(normal), BakedNormals.unpackZ(normal),
				from.shade()), light);
	}

	void smooth(PackedQuad quad, BlockLight at) {
		if (storage == null) {
			storage = new EnhancedAoRenderStorage();
		}
		ModelBlockRenderer.calculateShape(at.region, at.traits.state, at.pos, quad.quad, storage);
		storage.captureQuad(quad.quad);
		storage.calculate(at.region, at.traits.state, at.pos, quad.quad.direction(), quad.quad.shade());
		for (int i = 0; i < 4; i++) {
			at.shades.set(i, storage.brightness[i], storage.lightmap[i]);
		}
	}
}
