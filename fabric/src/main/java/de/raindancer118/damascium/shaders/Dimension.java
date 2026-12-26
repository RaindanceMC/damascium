// How programs are put together and whose constants count comes from Iris (ProgramSet, LGPL-3.0, https://github.com/IrisShaders/Iris).
package de.raindancer118.damascium.shaders;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Everything that a pack draws in one dimension, after the preprocessor. */
public final class Dimension {
	/** Terrain like Minecraft draws it. The light of its sides comes with the color, see {@link #knowsTerrain}. */
	private static final String PLAIN_VERTEX = """
			#version 120
			varying vec2 at;
			varying vec2 light;
			varying vec3 place;
			varying vec4 tint;
			void main() {
				gl_Position = ftransform();
				at = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
				light = (gl_TextureMatrix[1] * gl_MultiTexCoord1).xy;
				place = gl_Vertex.xyz;
				tint = gl_Color;
			}
			""";
	private static final String PLAIN_FRAGMENT = """
			#version 120
			uniform sampler2D gtexture;
			uniform sampler2D lightmap;
			uniform int fogShape;
			varying vec2 at;
			varying vec2 light;
			varying vec3 place;
			varying vec4 tint;
			/* DRAWBUFFERS:0 */
			void main() {
				vec4 color = texture2D(gtexture, at) * tint;
				color.rgb *= texture2D(lightmap, light).rgb;
				float away = fogShape == 1 ? max(length(place.xz), abs(place.y)) : length(place);
				float fog = away < gl_Fog.end ? smoothstep(gl_Fog.start, gl_Fog.end, away) : 1.0;
				gl_FragData[0] = vec4(mix(color.rgb, gl_Fog.color.rgb, fog * gl_Fog.color.a), color.a);
			}
			""";

	/** One number of a {@link Pass}. The compute shaders run first, the program may be null. */
	public record Step(int index, List<Compute> computes, Program program) {}

	/** Where the files come from, e.g. "/world0". Dimensions with the same folder have the same programs. */
	public final String folder;
	public final Directives directives = new Directives();
	/** They run before the final program. */
	public final List<Compute> finalComputes;
	private final Map<ProgramId, Program> programs = new EnumMap<>(ProgramId.class);
	private final Map<Pass, List<Step>> steps = new EnumMap<>(Pass.class);
	private final Map<String, Preprocessor.Result> sources;
	private final PackProperties properties;
	private final Warnings warnings;
	/** For packs without one for blocks, the same for the shadow map. Null until somebody asks. */
	private Program plain;
	private Program plainShadow;

	/** @param sources by the names of their files, like "composite1.fsh" */
	Dimension(String folder, Map<String, Preprocessor.Result> sources, PackProperties properties, Warnings warnings) {
		this.folder = folder;
		this.sources = sources;
		this.properties = properties;
		this.warnings = warnings;
		for (var id : ProgramId.values()) {
			var program = read(id.file, id.blend());
			if (program != null) {
				programs.put(id, program);
			}
		}
		for (var pass : Pass.values()) {
			var list = new ArrayList<Step>();
			for (int i = 0; i < Pass.MOST; i++) {
				// The setup has nothing to draw to
				var program = pass == Pass.SETUP ? null : read(pass.file(i), null);
				var computes = computes(pass.file(i), pass != Pass.SETUP);
				if (program != null || !computes.isEmpty()) {
					list.add(new Step(i, computes, program));
				}
			}
			steps.put(pass, List.copyOf(list));
		}
		finalComputes = computes(ProgramId.FINAL.file, true);
		// In this order, because the last one that sets a constant wins
		acceptDirectives(Pass.SHADOWCOMP);
		acceptDirectives(Pass.BEGIN);
		acceptDirectives(Pass.PREPARE);
		programs.values().forEach(this::acceptDirectives);
		acceptDirectives(Pass.DEFERRED);
		acceptDirectives(Pass.COMPOSITE);
	}

	/** The program of the pack itself, or null. */
	public Program own(ProgramId id) {
		return programs.get(id);
	}

	/** The program or what takes its place, null if the game has to draw without the pack. */
	public Program program(ProgramId id) {
		while (id != null && !programs.containsKey(id)) {
			id = id.fallback;
		}
		return id == null ? null : programs.get(id);
	}

	/**
	 * Likewise for blocks of the world and their shadows, but never null: Minecraft does not draw them while there is a pack. Many packs
	 * only change the finished picture and have nothing for blocks.
	 */
	public Program terrain(ProgramId id) {
		var program = program(id);
		if (program != null) {
			return program;
		}
		if (id.isShadow()) {
			return plainShadow = plainShadow == null ? plain(ProgramId.SHADOW) : plainShadow;
		}
		return plain = plain == null ? plain(ProgramId.TERRAIN) : plain;
	}

	/** Whether the pack draws blocks itself. Otherwise their sides have to be as dark as Minecraft makes them. */
	public boolean knowsTerrain() {
		return program(ProgramId.TERRAIN_SOLID) != null;
	}

	/** Only the numbers that exist, in their order. */
	public List<Step> steps(Pass pass) {
		return steps.get(pass);
	}

	private Program read(String name, Blend usualBlend) {
		if (!sources.containsKey(name + Stage.FRAGMENT.ending)) {
			return null;
		}
		var stages = new Preprocessor.Result[Stage.values().length];
		for (var stage : Stage.values()) {
			stages[stage.ordinal()] = stage == Stage.COMPUTE ? null : sources.get(name + stage.ending);
		}
		return new Program(name, stages, usualBlend, properties, warnings);
	}

	private Program plain(ProgramId id) {
		var stages = new Preprocessor.Result[Stage.values().length];
		stages[Stage.VERTEX.ordinal()] = plain("plain.vsh", PLAIN_VERTEX);
		stages[Stage.FRAGMENT.ordinal()] = plain("plain.fsh", PLAIN_FRAGMENT);
		return new Program(id.file, stages, id.blend(), properties, warnings);
	}

	private Preprocessor.Result plain(String name, String text) {
		return Preprocessor.glsl(Unit.glsl(SourceFile.of(name, text), warnings), null, new Macros(), warnings);
	}

	/** @param letters whether "name_a" to "name_z" may follow */
	private List<Compute> computes(String name, boolean letters) {
		var computes = new ArrayList<Compute>();
		var first = sources.get(name + Stage.COMPUTE.ending);
		if (first != null) {
			computes.add(new Compute(name, first, properties, warnings));
		}
		for (char letter = 'a'; letters && letter <= 'z'; letter++) {
			String more = name + "_" + letter;
			var source = sources.get(more + Stage.COMPUTE.ending);
			if (source == null) {
				break;
			}
			computes.add(new Compute(more, source, properties, warnings));
		}
		return List.copyOf(computes);
	}

	private void acceptDirectives(Pass pass) {
		for (var step : steps.get(pass)) {
			if (step.program != null) {
				acceptDirectives(step.program);
			}
		}
	}

	private void acceptDirectives(Program program) {
		directives.accept(program.constants, warnings, program.name);
	}
}
