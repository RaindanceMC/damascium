#version 330 compatibility
#include "/lib/common.glsl"
#include "/lib/targets.glsl"
#include "/lib/soft.glsl"

const bool colortex10MipmapEnabled = true;

uniform sampler2D colortex10;

in vec2 uv;

/* RENDERTARGETS: 11 */
layout(location = 0) out vec3 glow;

// Light spreads in the eye, most of it not far
void main() {
	glow = textureLod(colortex10, uv, 0.0).rgb * 0.26 + softLook(colortex10, uv, 1.0) * 0.24 + softLook(colortex10, uv, 2.0) * 0.20
			+ softLook(colortex10, uv, 3.0) * 0.17 + softLook(colortex10, uv, 4.0) * 0.13;
}
