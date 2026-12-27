package de.raindancer118.damascium.engine;

/**
 * What the player's settings and resource packs say about meshes.
 * @param biomeBlend how many blocks around each one its biome colours are blended with
 * @param shapes of all quads that are built like this
 * @param pack null for Minecraft's own look
 */
record MeshStyle(BlockModels models, boolean smoothLight, int biomeBlend, QuadShapes shapes, PackLook pack) {
	MeshStyle(BlockModels models, boolean smoothLight, int biomeBlend, PackLook pack) {
		this(models, smoothLight, biomeBlend, new QuadShapes(), pack);
	}

	MeshStyle(BlockModels models, boolean smoothLight, int biomeBlend) {
		this(models, smoothLight, biomeBlend, null);
	}
}
