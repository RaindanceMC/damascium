#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:fog.glsl>
#include <minecraft:oit.glsl>

// One of the small things that SwarmPainter draws. Fog and transparency are Minecraft's, so it fades away like every particle
uniform sampler2D Sampler0;

layout(location = 0) in vec2 at;
layout(location = 1) in vec2 away; // as a ball and as a cylinder
layout(location = 2) flat in vec4 paint;

#ifndef OIT_ALPHA_ONLY
layout(location = 0) out vec4 fragColor;
#endif

const float LEAST_ALPHA = 0.02;

void main() {
	vec4 seen = paint * ColorModulator * texture(Sampler0, at);
	if (seen.a < LEAST_ALPHA) {
		discard;
	}
#ifdef OIT_ALPHA_ONLY
	executeAlphaOnlyPhase(gl_FragCoord.z, seen.a);
#else
	seen = apply_fog(seen, away.x, away.y, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
#ifdef OIT_ACCUMULATE
	seen = sampleColorForAccumulation(seen);
#endif
	fragColor = seen;
#endif
}
