package de.raindancer118.damascium.engine;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Puts the light of the sky and what is in the air into Minecraft's own shader for the pixels of terrain. See {@link Mood}. */
final class AirEdit {
	private static final String MAIN = "void main() {\n";
	private static final Pattern COLOR = Pattern.compile("(?m)^ *vec4 color = .*\\bvertexColor\\b.*;\n");
	private static final String INPUTS = """
			#ifdef AIR
			layout(location = 5) in vec3 from;
			layout(location = 6) in vec2 underneath;
			#include "mood.glsl"
			#include "air.glsl"
			#ifdef MIRROR
			layout(location = 7) flat in float isWater;
			#include "include/waves.glsl"
			#include "mirror.glsl"
			#endif
			#endif
			""";
	/** The mean color of still water, because what a texture shows of waves would stand still in the reflection. */
	private static final String LIGHT = """
			    #ifdef AIR
			    vec3 toTheRight = dFdx(from);
			    vec3 upwards = dFdy(from);
			    vec3 facing = normalize(cross(toTheRight, upwards));
			    facing = faceforward(facing, from, facing);
			    #ifdef MIRROR
			    if (isWater > 0.5 && Mirror > 0.0) {
			        color = textureLod(Sampler0, WaterTexel, 4.0) * vec4(vertexColor.rgb, min(vertexColor.a, 1.0));
			    }
			    #endif
			    color.rgb = underSky(color.rgb, facing, underneath);
			    #ifdef MIRROR
			    if (isWater > 0.5) {
			        color = mirrored(color, from, facing, underneath.x, max(length(toTheRight), length(upwards)), FogColor.rgb);
			    }
			    #endif
			    color.rgb = throughAir(color.rgb, from, FogColor.rgb);
			    #endif
			""";

	private AirEdit() {}

	/** @return whether this is a shader as Minecraft has it, or one that is close enough */
	static boolean fits(String pixels) {
		var color = COLOR.matcher(pixels);
		return pixels.contains(MAIN) && color.find() && !color.find() && pixels.contains("FogColor");
	}

	/** Only if it {@link #fits}. Without the switch AIR the shader stays the same. */
	static String of(String pixels) {
		var inputs = ShaderTexts.withIncludes(INPUTS);
		return COLOR.matcher(pixels.replace(MAIN, inputs + MAIN)).replaceFirst(line -> Matcher.quoteReplacement(line.group() + LIGHT));
	}
}
