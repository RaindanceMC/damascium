package de.raindancer118.damascium.shading;

import de.raindancer118.damascium.shaders.Directives;
import de.raindancer118.damascium.shaders.Shader;
import de.raindancer118.damascium.shaders.TextureStage;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/** Knows which of the {@link TextureUnits} the samplers of a program read, by their names and by what the program is for. */
final class SamplerUnits {
	private static final int NONE = -1;

	private final Textures textures;
	private final Directives directives;
	/** How many color buffers the shadow has. */
	private final int shadowColors;

	SamplerUnits(Textures textures, Directives directives) {
		this.textures = textures;
		this.directives = directives;
		shadowColors = directives.shadowColors.length;
	}

	/**
	 * For programs that work on the whole screen.
	 * @param written which color buffers a program of the same pass has already drawn into
	 */
	Function<Shader, ToIntFunction<Shader.Uniform>> ofScreen(TextureStage stage, boolean[] written) {
		return shader -> sampler -> {
			int unit = ofScreen(sampler, shader, stage, written);
			return unit == NONE ? TextureUnits.COLORS : unit;
		};
	}

	private int ofScreen(Shader.Uniform sampler, Shader shader, TextureStage stage, boolean[] written) {
		int color = TextureUnits.color(sampler.name());
		// What was drawn counts more than a picture that the pack has put in its place, but it has no third dimension
		int override = color >= 0 && written[color] && sampler.type().endsWith("sampler2D") ? NONE : textures.override(stage, sampler);
		if (override >= 0) {
			return override;
		}
		return color >= 0 ? TextureUnits.COLORS + color : ofAll(sampler.name(), shader);
	}

	/**
	 * For programs that draw things of the world.
	 * @param textured whether the vertices have texture coordinates, and light likewise
	 */
	ToIntFunction<Shader.Uniform> ofWorld(Shader shader, boolean textured, boolean lit) {
		return sampler -> {
			int unit = ofWorld(sampler, shader, lit);
			if (unit != NONE) {
				return unit;
			}
			return textured ? TextureUnits.ALBEDO : TextureUnits.WHITE;
		};
	}

	private int ofWorld(Shader.Uniform sampler, Shader shader, boolean lit) {
		int override = textures.override(TextureStage.GBUFFERS, sampler);
		if (override >= 0) {
			return override;
		}
		String name = sampler.name();
		int color = TextureUnits.color(name);
		if (color >= 0) {
			return color < TextureUnits.WORLD_COLORS ? NONE : TextureUnits.COLORS + color;
		}
		return switch (name) {
			case "lightmap" -> lit ? TextureUnits.LIGHT : TextureUnits.WHITE;
			case "iris_overlay" -> TextureUnits.OVERLAY;
			case "normals" -> TextureUnits.NORMALS;
			case "specular" -> TextureUnits.SPECULAR;
			default -> ofAll(name, shader);
		};
	}

	/** What every program may read. */
	private int ofAll(String name, Shader shader) {
		int custom = textures.custom(name);
		if (custom >= 0) {
			return custom;
		}
		return switch (name) {
			case "noisetex" -> TextureUnits.NOISE;
			case "iris_centerDepthSmooth" -> TextureUnits.CENTER_DEPTH;
			case "iris_NearDepth" -> TextureUnits.NEAR_DEPTH;
			case "iris_Atlas" -> TextureUnits.ALBEDO;
			case "damascium_Marks" -> TextureUnits.MARKS;
			case "damascium_FarDepth" -> TextureUnits.DISTANT_DEPTHS;
			case "gdepthtex", "depthtex0" -> TextureUnits.DEPTHS;
			case "depthtex1" -> TextureUnits.DEPTHS + 1;
			case "depthtex2" -> TextureUnits.DEPTHS + 2;
			case "dhDepthTex", "dhDepthTex0" -> TextureUnits.DISTANT_DEPTHS;
			case "dhDepthTex1" -> TextureUnits.DISTANT_DEPTHS + 1;
			case "watershadow", "shadowtex0" -> TextureUnits.SHADOW_DEPTHS;
			case "shadow" -> TextureUnits.SHADOW_DEPTHS + (hasSampler(shader, "watershadow") ? 1 : 0);
			case "shadowtex1" -> TextureUnits.SHADOW_DEPTHS + 1;
			case "shadowtex0HW" -> TextureUnits.SHADOW_COMPARED;
			case "shadowtex1HW" -> TextureUnits.SHADOW_COMPARED + 1;
			default -> {
				int color = shadowColor(name);
				yield color < 0 ? NONE : TextureUnits.SHADOW_COLORS + color;
			}
		};
	}

	private static boolean hasSampler(Shader shader, String name) {
		return shader.samplers.stream().anyMatch(sampler -> sampler.name().equals(name));
	}

	/**
	 * Whether there are surely no smaller versions of the texture behind a sampler.
	 * @param isPlain whether what is drawn has no texture of its own, nor maps of its surface
	 */
	boolean hasOneSize(String name, Shader shader, boolean isPlain) {
		return shader.samplers.stream().filter(sampler -> sampler.name().equals(name)).anyMatch(sampler -> {
			int unit = ofWorld(sampler, shader, true);
			return isPlain && unit == NONE || hasOneSize(unit, directives, isPlain) || textures.hasOneSize(unit);
		});
	}

	static boolean hasOneSize(int unit, Directives directives, boolean isPlain) {
		if (unit >= TextureUnits.SHADOW_COLORS && unit < TextureUnits.NOISE) {
			return !directives.shadowColors[unit - TextureUnits.SHADOW_COLORS].mipmap;
		}
		if (unit >= TextureUnits.SHADOW_DEPTHS && unit < TextureUnits.SHADOW_COLORS) {
			return !directives.shadowDepths[(unit - TextureUnits.SHADOW_DEPTHS) % 2].mipmap;
		}
		return isPlain && (unit == TextureUnits.NORMALS || unit == TextureUnits.SPECULAR) || unit == TextureUnits.LIGHT
				|| unit >= TextureUnits.DEPTHS && unit < TextureUnits.SHADOW_DEPTHS || unit == TextureUnits.CENTER_DEPTH
				|| unit >= TextureUnits.DISTANT_DEPTHS && unit <= TextureUnits.NEAR_DEPTH;
	}

	/** The number of a color buffer of the shadow, -1 if the name means something else. */
	int shadowColor(String name) {
		return name.equals("shadowcolor") ? 0 : TextureUnits.numbered(name, "shadowcolor", shadowColors);
	}
}
