package de.raindancer118.damascium.platform;

import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.neoforged.neoforge.client.model.quad.BakedNormals;

/** Which way quads point. NeoForge writes that down for all it bakes, and a mod may say something else. */
final class Normals {
	private Normals() {}

	/** @return whether the quad points where its corners say */
	static boolean areUsual(BakedQuad quad) {
		var normals = quad.bakedNormals();
		if (normals == BakedNormals.UNSPECIFIED) {
			return true;
		}
		int own = BakedNormals.computeQuadNormal(quad.position0(), quad.position1(), quad.position2(), quad.position3());
		for (int corner = 0; corner < 4; corner++) {
			int normal = normals.normal(corner);
			if (normal != own && !BakedNormals.isUnspecified(normal)) {
				return false;
			}
		}
		return true;
	}
}
