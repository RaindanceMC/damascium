package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.shading.TerrainPasses;

/** How meshes have to look for whatever draws them. */
record Style(boolean marks, boolean shadesItself, boolean occlusionInAlpha, float occlusion) {
	static final Style MINECRAFT = new Style(false, false, false, 1);

	static Style of(TerrainPasses passes) {
		return passes == null ? MINECRAFT : new Style(true, passes.shadesItself(), passes.occlusionInAlpha(), passes.occlusion());
	}
}
