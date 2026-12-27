#version 330
#extension GL_ARB_separate_shader_objects : require

// Drawn over the light map, so that everything that is lit takes on the color of the time of day. See Air.tint. What is there gets
// multiplied with twice of this
#include "mood.glsl"

layout(location = 0) out vec4 color;

const vec3 TORCH = vec3(1.04, 0.98, 0.88);

void main() {
	vec2 light = floor(gl_FragCoord.xy) / 15.0; // of blocks and of the sky
	float ofSky = light.y * (1.0 - light.x * SkyByTorch) * Sunlight;
	float ofTorch = light.x * (1.0 - light.y * TorchUnderSky) * Sunlight;
	color = vec4(0.5 * mix(vec3(1.0), Tint, ofSky) * mix(vec3(1.0), TORCH, ofTorch), 1.0);
}
