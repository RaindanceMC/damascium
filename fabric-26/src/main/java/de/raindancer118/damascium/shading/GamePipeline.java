package de.raindancer118.damascium.shading;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import de.raindancer118.damascium.engine.PipelineCopy;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LoadingOverlay;

/**
 * A pipeline of Minecraft, under the name that its shader had in 1.21.1. {@link Substitutes} knows them by these, and several pipelines may
 * share one.
 */
final class GamePipeline {
	private static final Map<RenderPipeline, GamePipeline> ALL = new IdentityHashMap<>();
	private static final String FOLDER = "core/";
	/** The shaders that have been called something else since then. */
	private static final Map<String, String> OLD = Map.of("sky", "position", "stars", "position", "gui", "position_color", "glint",
			"rendertype_glint", "rendertype_world_border", "position_tex", "world_border", "position_tex", "clouds", "rendertype_clouds");

	private static final VertexFormat NO_VERTICES = VertexFormat.builder(0).build();

	private final String name;
	private final VertexFormat format;

	GamePipeline(String name, VertexFormat format) {
		this.name = name;
		this.format = format;
	}

	static GamePipeline of(RenderPipeline pipeline) {
		var known = ALL.get(pipeline);
		if (known == null) {
			var format = pipeline.getVertexFormatBinding(0);
			known = new GamePipeline(name(pipeline), format == null ? NO_VERTICES : format);
			ALL.put(pipeline, known);
		}
		return known;
	}

	/** One of each kind that a pack could draw. */
	static List<GamePipeline> all() {
		var seen = new java.util.HashSet<String>();
		return PipelineCopy.all().map(GamePipeline::of).filter(shader -> Substitutes.KNOWN.contains(shader.name))
				.filter(shader -> seen.add(shader.name + shader.format)).toList();
	}

	/** Whether there is anything yet that they could stand for. */
	static boolean areLoaded() {
		return !(Minecraft.getInstance().gui.overlay() instanceof LoadingOverlay) || Minecraft.getInstance().level != null;
	}

	/** What kind of thing a pipeline draws follows from its shader and what is switched on in there, also for those of other mods. */
	static String name(RenderPipeline pipeline) {
		var shader = pipeline.getShaders().get(ShaderType.VERTEX);
		if (!shader.getNamespace().equals("minecraft") || !shader.getPath().startsWith(FOLDER)) {
			return shader.toString();
		}
		String file = shader.getPath().substring(FOLDER.length());
		var defines = pipeline.getShaderDefines();
		var colors = pipeline.getColorTargetStates();
		boolean blends = !colors.isEmpty() && colors.getFirst() != null && colors.getFirst().blendFunction().isPresent();
		boolean hasHoles = defines.values().containsKey("ALPHA_CUTOUT");
		return switch (file) {
			case "block" -> blends ? "rendertype_translucent" : hasHoles ? "rendertype_cutout" : "rendertype_solid";
			case "text", "text_background" -> text(file, defines.flags());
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

	private static String text(String file, Set<String> flags) {
		return "rendertype_" + (flags.contains("IS_GRAYSCALE") ? "text_intensity" : file)
				+ (flags.contains("AFFECTED_BY_FOG_AND_LIGHT") ? "" : "_see_through");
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
