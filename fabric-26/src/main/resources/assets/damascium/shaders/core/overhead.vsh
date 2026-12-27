#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:projection.glsl>
#include "mood.glsl"

layout(location = 0) out vec3 direction;

void main() {
	vec2 corner = vec2(gl_VertexIndex & 1, gl_VertexIndex >> 1) * 4.0 - 1.0;
	// Any depth between both ends of it will do
	vec4 seen = inverse(ProjMat * FromWorld) * vec4(corner, 0.5, 1.0);
	direction = seen.xyz / seen.w;
	gl_Position = vec4(corner, 0.0, 1.0);
}
