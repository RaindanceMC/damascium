#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:fog.glsl>
#include <minecraft:oit.glsl>

// Colors one streak of rain or snow as Minecraft does with the whole curtain
uniform sampler2D Sampler0;

layout(location = 0) in vec2 at;
layout(location = 1) in vec2 place;
layout(location = 2) flat in vec4 paint;
layout(location = 3) flat in vec4 balls;
layout(location = 4) flat in vec4 cylinders;

#ifndef OIT_ALPHA_ONLY
layout(location = 0) out vec4 fragColor;
#endif

// Straight between the corners of either triangle of the curtain
float distanceHere(vec4 corners) {
	return place.x >= place.y ? corners.x + place.x * (corners.y - corners.x) + place.y * (corners.z - corners.y)
		: corners.x + place.y * (corners.w - corners.x) + place.x * (corners.z - corners.w);
}

void main() {
	vec4 seen = texture(Sampler0, at) * paint * ColorModulator;
	if (seen.a < 0.1) {
		discard;
	}
#ifdef OIT_ALPHA_ONLY
	executeAlphaOnlyPhase(gl_FragCoord.z, seen.a);
#else
	seen = apply_fog(seen, distanceHere(balls), distanceHere(cylinders), FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart,
		FogRenderDistanceEnd, FogColor);
#ifdef OIT_ACCUMULATE
	seen = sampleColorForAccumulation(seen);
#endif
	fragColor = seen;
#endif
}
