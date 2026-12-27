#version 330
#extension GL_ARB_separate_shader_objects : require

// Paints a quarter of the northern lights
#include "mood.glsl"
#include "aurora.glsl"

layout(location = 0) out vec4 color;

const float SIZE = 512.0;

void main() {
	vec2 at = vec2(gl_FragCoord.x, SIZE - gl_FragCoord.y) / SIZE;
	vec3 light;
	if (!isPainted(at, gl_FragCoord.xy, Turn, Tonight, Seconds, light)) {
		discard;
	}
	color = vec4(light * Aurora, 0.12);
}
