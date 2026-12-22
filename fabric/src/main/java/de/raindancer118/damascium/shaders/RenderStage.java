package de.raindancer118.damascium.shaders;

/** What is being drawn, as MC_RENDER_STAGE_ and the uniform renderStage tell the pack. Iris defined the order, the ordinal is the value. */
public enum RenderStage {
	NONE, SKY, SUNSET, CUSTOM_SKY, SUN, MOON, STARS, VOID, TERRAIN_SOLID, TERRAIN_CUTOUT_MIPPED, TERRAIN_CUTOUT, ENTITIES, BLOCK_ENTITIES, DESTROY,
	OUTLINE, DEBUG, HAND_SOLID, TERRAIN_TRANSLUCENT, TRIPWIRE, PARTICLES, CLOUDS, RAIN_SNOW, WORLD_BORDER, HAND_TRANSLUCENT
}
