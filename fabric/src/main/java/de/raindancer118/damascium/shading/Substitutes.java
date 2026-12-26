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
	/**
	 * A program and how it has to be made.
	 *
	 * @param test which pixels are left out unless the pack says something else
	 * @param bright whether it glows on its own instead of getting the light of its place
	 */
	record Choice(ProgramId program, AlphaTest test, boolean bright) {
		private Choice(ProgramId program, AlphaTest test) {
			this(program, test, false);
		}

		private Choice glowing() {
			return new Choice(program, test, true);
		}
	}

	/** For particles that are drawn apart from the solid ones. */
	static final Choice LATE_PARTICLES = new Choice(ProgramId.PARTICLES_TRANSLUCENT, AlphaTest.CUTOUT);
	static final Set<RenderStage> SKY = Set.of(RenderStage.SKY, RenderStage.SUNSET, RenderStage.SUN, RenderStage.MOON, RenderStage.STARS,
			RenderStage.VOID, RenderStage.CUSTOM_SKY);

	/** Everything that {@link #of} knows, under the names of Minecraft 1.21.1. */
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
		if (SKY.contains(stage)) {
			var ofSky = sky(shader);
			if (ofSky != null) {
				return ofSky;
			}
		}
		if (stage == RenderStage.HAND_SOLID || stage == RenderStage.HAND_TRANSLUCENT) {
			var ofHand = hand(shader, stage == RenderStage.HAND_SOLID ? ProgramId.HAND : ProgramId.HAND_WATER);
			if (ofHand != null) {
				return ofHand;
			}
		}
		if (isMoving(stage) && isTerrain(shader)) {
			return choice(ProgramId.BLOCK, AlphaTest.CUTOUT);
		}
		if (stage == RenderStage.BLOCK_ENTITIES) {
			var ofBlock = blockEntity(shader);
			if (ofBlock != null) {
				return ofBlock;
			}
		}
		if (stage == RenderStage.RAIN_SNOW && shader.equals("particle")) {
			return choice(ProgramId.WEATHER, AlphaTest.CUTOUT);
		}
		return anywhere(shader);
	}

	/** @return null if the shader draws the same in the sky as anywhere else, and likewise for the next ones */
	private static Choice sky(String shader) {
		return switch (shader) {
			case "position" -> choice(ProgramId.SKY_BASIC, AlphaTest.OFF);
			case "position_color" -> choice(ProgramId.SKY_BASIC, AlphaTest.VISIBLE);
			case "position_tex", "position_tex_color" -> choice(ProgramId.SKY_TEXTURED, AlphaTest.OFF);
			default -> null;
		};
	}

	/** @param program the one for the hand, or for what is translucent in it */
	private static Choice hand(String shader, ProgramId program) {
		return switch (shader) {
			case "rendertype_solid", "rendertype_cutout_mipped", "rendertype_cutout", "rendertype_translucent", "rendertype_tripwire",
					"rendertype_translucent_moving_block", "rendertype_entity_solid", "rendertype_armor_cutout_no_cull",
					"rendertype_entity_cutout", "rendertype_entity_cutout_no_cull", "rendertype_entity_decal",
					"rendertype_entity_cutout_no_cull_z_offset", "rendertype_entity_smooth_cutout", "rendertype_entity_shadow",
					"rendertype_item_entity_translucent_cull", "rendertype_entity_translucent_cull", "rendertype_entity_translucent",
					"rendertype_entity_no_outline", "rendertype_breeze_wind" ->
				choice(program, AlphaTest.CUTOUT);
			case "rendertype_entity_translucent_emissive" -> choice(program, AlphaTest.CUTOUT).glowing();
			case "rendertype_text", "rendertype_text_see_through", "rendertype_text_intensity", "rendertype_text_intensity_see_through",
					"position_color_tex_lightmap" ->
				choice(program, AlphaTest.VISIBLE);
			default -> null;
		};
	}

	private static Choice blockEntity(String shader) {
		return switch (shader) {
			case "rendertype_entity_solid", "rendertype_armor_cutout_no_cull", "rendertype_entity_cutout",
					"rendertype_entity_cutout_no_cull", "rendertype_entity_decal", "rendertype_entity_cutout_no_cull_z_offset",
					"rendertype_entity_smooth_cutout", "rendertype_entity_shadow", "rendertype_water_mask" ->
				choice(ProgramId.BLOCK, AlphaTest.CUTOUT);
			case "rendertype_eyes", "rendertype_entity_translucent_emissive", "rendertype_energy_swirl" ->
				choice(ProgramId.BLOCK, AlphaTest.CUTOUT).glowing();
			case "rendertype_item_entity_translucent_cull", "rendertype_entity_translucent_cull", "rendertype_entity_translucent",
					"rendertype_entity_no_outline", "rendertype_breeze_wind", "rendertype_text", "rendertype_text_see_through",
					"rendertype_text_intensity", "rendertype_text_intensity_see_through", "position_color_tex_lightmap" ->
				choice(ProgramId.BLOCK_TRANSLUCENT, AlphaTest.CUTOUT);
			default -> null;
		};
	}

	private static Choice anywhere(String shader) {
		return switch (shader) {
			case "position", "rendertype_leash", "position_color_lightmap" -> choice(ProgramId.BASIC, AlphaTest.OFF);
			case "position_color" -> choice(ProgramId.BASIC, AlphaTest.VISIBLE);
			case "position_tex" -> choice(ProgramId.TEXTURED, AlphaTest.VISIBLE);
			case "position_tex_color" -> choice(ProgramId.TEXTURED, AlphaTest.CUTOUT);
			case "particle" -> choice(ProgramId.PARTICLES, AlphaTest.CUTOUT);
			case "rendertype_clouds" -> choice(ProgramId.CLOUDS, AlphaTest.CUTOUT);
			case "rendertype_solid" -> choice(ProgramId.TERRAIN_SOLID, AlphaTest.OFF);
			case "rendertype_cutout_mipped", "rendertype_cutout" -> choice(ProgramId.TERRAIN_CUTOUT, AlphaTest.CUTOUT);
			case "rendertype_translucent", "rendertype_tripwire", "rendertype_translucent_moving_block" ->
				choice(ProgramId.WATER, AlphaTest.OFF);
			case "rendertype_entity_solid", "rendertype_water_mask" -> choice(ProgramId.ENTITIES, AlphaTest.OFF);
			case "rendertype_armor_cutout_no_cull", "rendertype_entity_cutout", "rendertype_entity_cutout_no_cull",
					"rendertype_entity_decal", "rendertype_entity_cutout_no_cull_z_offset", "rendertype_entity_smooth_cutout",
					"rendertype_entity_shadow" ->
				choice(ProgramId.ENTITIES, AlphaTest.CUTOUT);
			case "rendertype_entity_alpha" -> choice(ProgramId.ENTITIES, AlphaTest.VERTEX);
			case "rendertype_energy_swirl" -> choice(ProgramId.ENTITIES, AlphaTest.CUTOUT).glowing();
			case "rendertype_item_entity_translucent_cull", "rendertype_entity_translucent_cull", "rendertype_entity_translucent",
					"rendertype_entity_no_outline", "rendertype_breeze_wind", "position_color_tex_lightmap" ->
				choice(ProgramId.ENTITIES_TRANSLUCENT, AlphaTest.CUTOUT);
			case "rendertype_text", "rendertype_text_intensity", "rendertype_text_background" -> choice(ProgramId.TEXT, AlphaTest.CUTOUT);
			case "rendertype_text_see_through", "rendertype_text_intensity_see_through", "rendertype_text_background_see_through" ->
				choice(ProgramId.TEXT_SEE_THROUGH, AlphaTest.CUTOUT);
			case "rendertype_eyes" -> choice(ProgramId.SPIDER_EYES, AlphaTest.VISIBLE).glowing();
			case "rendertype_entity_translucent_emissive" -> choice(ProgramId.SPIDER_EYES, AlphaTest.CUTOUT).glowing();
			case "rendertype_beacon_beam" -> choice(ProgramId.BEACON_BEAM, AlphaTest.OFF).glowing();
			case "rendertype_lightning" -> choice(ProgramId.LIGHTNING, AlphaTest.OFF).glowing();
			case "rendertype_lines" -> choice(ProgramId.LINE, AlphaTest.OFF);
			case "rendertype_crumbling" -> choice(ProgramId.DAMAGED_BLOCK, AlphaTest.CUTOUT).glowing();
			default -> choice(ProgramId.ARMOR_GLINT, AlphaTest.VISIBLE);
		};
	}

	/** Pistons and the like are drawn as terrain, but by an entity or a block entity. */
	private static boolean isMoving(RenderStage stage) {
		return stage == RenderStage.ENTITIES || stage == RenderStage.BLOCK_ENTITIES;
	}

	private static boolean isTerrain(String shader) {
		return switch (shader) {
			case "rendertype_solid", "rendertype_cutout_mipped", "rendertype_cutout", "rendertype_translucent", "rendertype_tripwire",
					"rendertype_translucent_moving_block" ->
				true;
			default -> false;
		};
	}

	private static Choice shadow(String shader, RenderStage stage) {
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
			default -> choice(stage == RenderStage.BLOCK_ENTITIES ? ProgramId.SHADOW_BLOCK : ProgramId.SHADOW_ENTITIES, AlphaTest.CUTOUT);
		};
	}
}
