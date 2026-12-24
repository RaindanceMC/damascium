package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.shading.TerrainPasses;

/** How meshes have to look for whatever draws them. */
record MeshStyle(boolean marks, boolean shadesItself, boolean occlusionInAlpha, float occlusion) {
	static final MeshStyle MINECRAFT = new MeshStyle(false, false, false, 1);

	static MeshStyle of(TerrainPasses passes) {
		return passes == null ? MINECRAFT : new MeshStyle(true, passes.shadesItself(), passes.occlusionInAlpha(), passes.occlusion());
	}
}
