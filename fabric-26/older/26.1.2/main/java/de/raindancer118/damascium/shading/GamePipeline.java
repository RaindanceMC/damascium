package de.raindancer118.damascium.shading;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.client.renderer.RenderPipelines;

/**
 * A pipeline of Minecraft, under the name that its shader had in 1.21.1. {@link Substitutes} knows them by these, and several pipelines may
 * share one.
 */
final class GamePipeline {
	private static final Map<RenderPipeline, GamePipeline> ALL = new IdentityHashMap<>();
	private static final String FOLDER = "core/";
	/** The shaders that have been called something else since then. */
	private static final Map<String, String> OLD = Map.of("sky", "position", "stars", "position", "gui", "position_color", "glint",
			"rendertype_glint", "rendertype_world_border", "position_tex");

	private final String name;
	private final VertexFormat format;

	private GamePipeline(String name, VertexFormat format) {
		this.name = name;
		this.format = format;
	}

	static GamePipeline of(RenderPipeline pipeline) {
		var known = ALL.get(pipeline);
		if (known == null) {
			known = new GamePipeline(name(pipeline), pipeline.getVertexFormat());
			ALL.put(pipeline, known);
		}
		return known;
	}

	/** One of each kind that a pack could draw. */
	static List<GamePipeline> all() {
		var seen = new java.util.HashSet<String>();
		return RenderPipelines.getStaticPipelines().stream().map(GamePipeline::of).filter(shader -> Substitutes.KNOWN.contains(shader.name))
				.filter(shader -> seen.add(shader.name + shader.format)).toList();
	}

	/** Whether there is anything yet that they could stand for. */
	static boolean areLoaded() {
		return !(Minecraft.getInstance().getOverlay() instanceof LoadingOverlay) || Minecraft.getInstance().level != null;
	}

	/** What kind of thing a pipeline draws follows from its shader and what is switched on in there, also for those of other mods. */
	static String name(RenderPipeline pipeline) {
		var shader = pipeline.getVertexShader();
		if (!shader.getNamespace().equals("minecraft") || !shader.getPath().startsWith(FOLDER)) {
			return shader.toString();
		}
		String file = shader.getPath().substring(FOLDER.length());
		var defines = pipeline.getShaderDefines();
		boolean blends = pipeline.getColorTargetState().blendFunction().isPresent();
		boolean hasHoles = defines.values().containsKey("ALPHA_CUTOUT");
		return switch (file) {
			case "block" -> blends ? "rendertype_translucent" : hasHoles ? "rendertype_cutout" : "rendertype_solid";
			case "entity", "item" -> entity(defines.flags(), blends, hasHoles);
			default -> OLD.getOrDefault(file, file);
		};
	}

	private static String entity(Set<String> flags, boolean blends, boolean hasHoles) {
		boolean isLit = !flags.contains("NO_CARDINAL_LIGHTING");
		boolean isMoving = flags.contains("APPLY_TEXTURE_MATRIX");
		if (flags.contains("EMISSIVE")) {
			return isLit ? "rendertype_entity_translucent_emissive" : isMoving ? "rendertype_energy_swirl" : "rendertype_eyes";
		}
		if (isMoving) {
			return "rendertype_breeze_wind";
		}
		return blends ? "rendertype_entity_translucent" : hasHoles ? "rendertype_entity_cutout_no_cull" : "rendertype_entity_solid";
	}

	String getName() {
		return name;
	}

	VertexFormat getVertexFormat() {
		return format;
	}

	/** They have no vertices, only a list of faces. */
	boolean areClouds() {
		return name.equals("rendertype_clouds");
	}

	/** Beams of beacons, and the glow around them. Minecraft leaves out the depth of that, but some packs only find it with one. */
	boolean isBeam() {
		return name.equals("rendertype_beacon_beam");
	}
}
