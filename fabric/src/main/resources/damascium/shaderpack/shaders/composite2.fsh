#version 330 compatibility
#include "/lib/common.glsl"
#include "/lib/targets.glsl"

uniform sampler2D colortex3;

in vec2 uv;

/* RENDERTARGETS: 10 */
layout(location = 0) out vec3 small;

// The mean of 4 x 4 pixels, as each look between pixels already is the mean of 2 x 2
void main() {
	vec2 pixel = 1.0 / vec2(textureSize(colortex3, 0));
	small = 0.25 * (textureLod(colortex3, uv + vec2(-1.0, -1.0) * pixel, 0.0).rgb + textureLod(colortex3, uv + vec2(1.0, -1.0) * pixel, 0.0).rgb
			+ textureLod(colortex3, uv + vec2(-1.0, 1.0) * pixel, 0.0).rgb + textureLod(colortex3, uv + vec2(1.0, 1.0) * pixel, 0.0).rgb);
}
