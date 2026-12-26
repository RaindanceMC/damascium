// The programs and what replaces them come from Iris (ProgramId, LGPL-3.0, https://github.com/IrisShaders/Iris).
package de.raindancer118.damascium.shaders;

/** The programs that draw the world, named like their files. If a pack leaves one out, another takes its place. */
public enum ProgramId {
	SHADOW("shadow", null),
	SHADOW_SOLID("shadow_solid", SHADOW),
	SHADOW_CUTOUT("shadow_cutout", SHADOW),
	SHADOW_WATER("shadow_water", SHADOW),
	SHADOW_ENTITIES("shadow_entities", SHADOW),
	SHADOW_LIGHTNING("shadow_lightning", SHADOW_ENTITIES),
	SHADOW_BLOCK("shadow_block", SHADOW),
	BASIC("gbuffers_basic", null),
	LINE("gbuffers_line", BASIC),
	TEXTURED("gbuffers_textured", BASIC),
	TEXTURED_LIT("gbuffers_textured_lit", TEXTURED),
	SKY_BASIC("gbuffers_skybasic", BASIC),
	SKY_TEXTURED("gbuffers_skytextured", TEXTURED),
	CLOUDS("gbuffers_clouds", TEXTURED),
	TERRAIN("gbuffers_terrain", TEXTURED_LIT),
	TERRAIN_SOLID("gbuffers_terrain_solid", TERRAIN),
	TERRAIN_CUTOUT("gbuffers_terrain_cutout", TERRAIN),
	DAMAGED_BLOCK("gbuffers_damagedblock", TERRAIN),
	BLOCK("gbuffers_block", TERRAIN),
	BLOCK_TRANSLUCENT("gbuffers_block_translucent", BLOCK),
	BEACON_BEAM("gbuffers_beaconbeam", TEXTURED),
	ITEM("gbuffers_item", TEXTURED_LIT),
	ENTITIES("gbuffers_entities", TEXTURED_LIT),
	ENTITIES_TRANSLUCENT("gbuffers_entities_translucent", ENTITIES),
	/** This one and the next only exist here, see docs/PACKS.md. */
	TEXT("gbuffers_text", ENTITIES_TRANSLUCENT),
	TEXT_SEE_THROUGH("gbuffers_text_see_through", TEXT),
	LIGHTNING("gbuffers_lightning", ENTITIES),
	PARTICLES("gbuffers_particles", TEXTURED_LIT),
	PARTICLES_TRANSLUCENT("gbuffers_particles_translucent", PARTICLES),
	ENTITIES_GLOWING("gbuffers_entities_glowing", ENTITIES),
	ARMOR_GLINT("gbuffers_armor_glint", TEXTURED),
	SPIDER_EYES("gbuffers_spidereyes", TEXTURED),
	HAND("gbuffers_hand", TEXTURED_LIT),
	WEATHER("gbuffers_weather", TEXTURED_LIT),
	WATER("gbuffers_water", TERRAIN),
	HAND_WATER("gbuffers_hand_water", HAND),
	DH_TERRAIN("dh_terrain", null),
	DH_WATER("dh_water", DH_TERRAIN),
	DH_GENERIC("dh_generic", DH_TERRAIN),
	DH_SHADOW("dh_shadow", null),
	FINAL("final", null);

	/** The file without its ending. */
	public final String file;
	/** Or null. */
	public final ProgramId fallback;

	ProgramId(String file, ProgramId fallback) {
		this.file = file;
		this.fallback = fallback;
	}

	/** Whether it draws into the shadow map. The one for Distant Horizons does not count, its name begins with "dh_". */
	public boolean isShadow() {
		return file.startsWith("shadow");
	}

	/** How it blends if the pack does not say, null for what the game does itself. */
	Blend blend() {
		if (isShadow()) {
			return Blend.OFF;
		}
		return this == SPIDER_EYES ? Blend.of("SRC_ALPHA ONE ZERO ONE") : null;
	}
}
