package de.raindancer118.damascium.shading;

import de.raindancer118.damascium.shaders.AlphaTest;
import de.raindancer118.damascium.shaders.ProgramId;
import de.raindancer118.damascium.shaders.RenderStage;
import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * Which program of a pack draws what a shader of Minecraft would have drawn.
 *
 * <p>The choice is the one of Iris (ShaderKey and ShaderAccess, LGPL-3.0, https://github.com/IrisShaders/Iris).
 */
final class Substitutes {
	/** @param bright whether it glows on its own instead of getting the light of its place */
	record Choice(ProgramId program, AlphaTest test, boolean bright) {
		private Choice(ProgramId program, AlphaTest test) {
			this(program, test, false);
		}

		private Choice glowing() {
			return new Choice(program, test, true);
		}
	}

	/** For particles that are drawn apart from the solid ones */
	static final Choice LATE_PARTICLES = new Choice(ProgramId.PARTICLES_TRANSLUCENT, AlphaTest.CUTOUT);
	static final Set<RenderStage> SKY = Set.of(RenderStage.SKY, RenderStage.SUNSET, RenderStage.SUN, RenderStage.MOON, RenderStage.STARS,
			RenderStage.VOID, RenderStage.CUSTOM_SKY);

	/** Everything that {@link #of} knows, under the names of Minecraft 1.21.1 */
	static final Collection<String> KNOWN = List.of("position", "position_color", "position_tex", "position_tex_color",
			"position_color_lightmap", "position_color_tex_lightmap", "particle", "rendertype_solid", "rendertype_cutout_mipped",
			"rendertype_cutout", "rendertype_translucent", "rendertype_tripwire", "rendertype_translucent_moving_block",
			"rendertype_entity_solid", "rendertype_armor_cutout_no_cull", "rendertype_entity_cutout", "rendertype_entity_cutout_no_cull",
			"rendertype_entity_cutout_no_cull_z_offset", "rendertype_entity_smooth_cutout", "rendertype_entity_decal",
			"rendertype_entity_shadow", "rendertype_entity_alpha", "rendertype_item_entity_translucent_cull",
			"rendertype_entity_translucent_cull", "rendertype_entity_translucent", "rendertype_entity_translucent_emissive",
			"rendertype_entity_no_outline", "rendertype_breeze_wind", "rendertype_eyes", "rendertype_energy_swirl", "rendertype_water_mask",
			"rendertype_beacon_beam", "rendertype_leash", "rendertype_lightning", "rendertype_lines", "rendertype_crumbling",
			"rendertype_clouds", "rendertype_text", "rendertype_text_see_through", "rendertype_text_intensity",
			"rendertype_text_intensity_see_through", "rendertype_text_background", "rendertype_text_background_see_through",
			"rendertype_armor_entity_glint", "rendertype_glint_translucent", "rendertype_glint", "rendertype_glint_direct",
			"rendertype_entity_glint", "rendertype_entity_glint_direct");

	private Substitutes() {}

	private static Choice choice(ProgramId program, AlphaTest test) {
		return new Choice(program, test);
	}

	/** @return null if Minecraft's shader has to stay */
	static Choice of(String shader, RenderStage stage, boolean shadow) {
		if (!KNOWN.contains(shader)) {
			return null;
		}
		if (shadow) {
			return shadow(shader, stage);
		}
		boolean hand = stage == RenderStage.HAND_SOLID || stage == RenderStage.HAND_TRANSLUCENT;
		boolean block = stage == RenderStage.BLOCK_ENTITIES;
		var hands = stage == RenderStage.HAND_SOLID ? ProgramId.HAND : ProgramId.HAND_WATER;
		return switch (shader) {
			case "position" -> SKY.contains(stage) ? choice(ProgramId.SKY_BASIC, AlphaTest.OFF) : choice(ProgramId.BASIC, AlphaTest.OFF);
			case "position_color" -> choice(SKY.contains(stage) ? ProgramId.SKY_BASIC : ProgramId.BASIC, AlphaTest.VISIBLE);
			case "position_tex" ->
				SKY.contains(stage) ? choice(ProgramId.SKY_TEXTURED, AlphaTest.OFF) : choice(ProgramId.TEXTURED, AlphaTest.VISIBLE);
			case "position_tex_color" ->
				SKY.contains(stage) ? choice(ProgramId.SKY_TEXTURED, AlphaTest.OFF) : choice(ProgramId.TEXTURED, AlphaTest.CUTOUT);
			case "particle" -> stage == RenderStage.RAIN_SNOW ? choice(ProgramId.WEATHER, AlphaTest.CUTOUT)
					: choice(ProgramId.PARTICLES, AlphaTest.CUTOUT);
			case "rendertype_clouds" -> choice(ProgramId.CLOUDS, AlphaTest.CUTOUT);
			case "rendertype_solid" -> hand ? choice(hands, AlphaTest.CUTOUT)
					: isMoving(stage) ? choice(ProgramId.BLOCK, AlphaTest.CUTOUT)
							: choice(ProgramId.TERRAIN_SOLID, AlphaTest.OFF);
			case "rendertype_cutout_mipped", "rendertype_cutout" -> hand ? choice(hands, AlphaTest.CUTOUT)
					: isMoving(stage)
							? choice(ProgramId.BLOCK, AlphaTest.CUTOUT)
							: choice(ProgramId.TERRAIN_CUTOUT, AlphaTest.CUTOUT);
			case "rendertype_translucent", "rendertype_tripwire", "rendertype_translucent_moving_block" ->
				hand ? choice(hands, AlphaTest.CUTOUT)
						: isMoving(stage) ? choice(ProgramId.BLOCK, AlphaTest.CUTOUT) : choice(ProgramId.WATER, AlphaTest.OFF);
			case "rendertype_entity_solid" -> hand ? choice(hands, AlphaTest.CUTOUT)
					: block ? choice(ProgramId.BLOCK, AlphaTest.CUTOUT)
							: choice(ProgramId.ENTITIES, AlphaTest.OFF);
			case "rendertype_armor_cutout_no_cull", "rendertype_entity_cutout", "rendertype_entity_cutout_no_cull",
					"rendertype_entity_decal", "rendertype_entity_cutout_no_cull_z_offset", "rendertype_entity_smooth_cutout",
					"rendertype_entity_shadow" ->
				choice(hand ? hands : block ? ProgramId.BLOCK : ProgramId.ENTITIES, AlphaTest.CUTOUT);
			case "rendertype_entity_alpha" -> choice(ProgramId.ENTITIES, AlphaTest.VERTEX);
			case "rendertype_item_entity_translucent_cull", "rendertype_entity_translucent_cull", "rendertype_entity_translucent",
					"rendertype_entity_no_outline", "rendertype_breeze_wind" ->
				choice(hand ? hands : block ? ProgramId.BLOCK_TRANSLUCENT : ProgramId.ENTITIES_TRANSLUCENT, AlphaTest.CUTOUT);
			case "rendertype_eyes" ->
				block ? choice(ProgramId.BLOCK, AlphaTest.CUTOUT).glowing() : choice(ProgramId.SPIDER_EYES, AlphaTest.VISIBLE).glowing();
			case "rendertype_entity_translucent_emissive" -> (hand ? choice(hands, AlphaTest.CUTOUT)
					: block ? choice(ProgramId.BLOCK, AlphaTest.CUTOUT)
							: choice(ProgramId.SPIDER_EYES, AlphaTest.CUTOUT))
					.glowing();
			case "rendertype_energy_swirl" -> choice(block ? ProgramId.BLOCK : ProgramId.ENTITIES, AlphaTest.CUTOUT).glowing();
			case "rendertype_water_mask" -> choice(block ? ProgramId.BLOCK : ProgramId.ENTITIES, block ? AlphaTest.CUTOUT : AlphaTest.OFF);
			case "rendertype_beacon_beam" -> choice(ProgramId.BEACON_BEAM, AlphaTest.OFF).glowing();
			case "rendertype_lightning" -> choice(ProgramId.LIGHTNING, AlphaTest.OFF).glowing();
			case "rendertype_leash", "position_color_lightmap" -> choice(ProgramId.BASIC, AlphaTest.OFF);
			case "rendertype_lines" -> choice(ProgramId.LINE, AlphaTest.OFF);
			case "rendertype_crumbling" -> choice(ProgramId.DAMAGED_BLOCK, AlphaTest.CUTOUT).glowing();
			case "rendertype_text", "rendertype_text_see_through", "rendertype_text_intensity", "rendertype_text_intensity_see_through",
					"position_color_tex_lightmap" ->
				hand ? choice(hands, AlphaTest.VISIBLE)
						: choice(block ? ProgramId.BLOCK_TRANSLUCENT : ProgramId.ENTITIES_TRANSLUCENT, AlphaTest.CUTOUT);
			case "rendertype_text_background", "rendertype_text_background_see_through" ->
				choice(ProgramId.ENTITIES_TRANSLUCENT, AlphaTest.CUTOUT);
			default -> choice(ProgramId.ARMOR_GLINT, AlphaTest.VISIBLE);
		};
	}

	/** Pistons and the like are drawn as terrain, but by an entity or a block entity. */
	private static boolean isMoving(RenderStage stage) {
		return stage == RenderStage.ENTITIES || stage == RenderStage.BLOCK_ENTITIES;
	}

	private static Choice shadow(String shader, RenderStage stage) {
		boolean block = stage == RenderStage.BLOCK_ENTITIES;
		return switch (shader) {
			case "position", "rendertype_lines", "rendertype_leash", "position_color_lightmap" -> choice(ProgramId.SHADOW, AlphaTest.OFF);
			case "position_color", "position_tex" -> choice(ProgramId.SHADOW, AlphaTest.VISIBLE);
			case "position_tex_color", "particle", "rendertype_clouds" -> choice(ProgramId.SHADOW, AlphaTest.CUTOUT);
			case "rendertype_solid", "rendertype_cutout", "rendertype_cutout_mipped" -> choice(ProgramId.SHADOW_CUTOUT, AlphaTest.CUTOUT);
			case "rendertype_translucent", "rendertype_tripwire", "rendertype_translucent_moving_block" ->
				choice(ProgramId.SHADOW_WATER, AlphaTest.CUTOUT);
			case "rendertype_beacon_beam" -> choice(ProgramId.SHADOW_ENTITIES, AlphaTest.OFF).glowing();
			case "rendertype_lightning" -> choice(ProgramId.SHADOW_LIGHTNING, AlphaTest.OFF).glowing();
			case "rendertype_text", "rendertype_text_see_through", "rendertype_text_intensity", "rendertype_text_intensity_see_through",
					"rendertype_text_background", "rendertype_text_background_see_through", "position_color_tex_lightmap" ->
				choice(ProgramId.SHADOW_ENTITIES, AlphaTest.VISIBLE);
			default -> choice(block ? ProgramId.SHADOW_BLOCK : ProgramId.SHADOW_ENTITIES, AlphaTest.CUTOUT);
		};
	}
}
