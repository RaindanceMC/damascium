#version 330
#extension GL_ARB_separate_shader_objects : require

// Livelier colors, and the light around what shines
uniform sampler2D Picture;
uniform sampler2D Light;
#include "mood.glsl"
#include "grading.glsl"

layout(location = 0) out vec4 color;

void main() {
	vec4 from = texelFetch(Picture, ivec2(gl_FragCoord.xy), 0);
	vec3 seen = from.rgb;
	if (Bloom > 0.0) {
		seen = bloomed(seen, texture(Light, gl_FragCoord.xy / vec2(textureSize(Picture, 0))).rgb, Bloom);
	}
	if (Vividness > 0.0) {
		seen = vivid(seen, Vividness);
	}
	color = vec4(min(seen, 1.0), from.a);
}
