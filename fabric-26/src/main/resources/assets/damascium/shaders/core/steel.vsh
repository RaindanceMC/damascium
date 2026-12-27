#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:projection.glsl>

layout(location = 0) in vec3 Position; // and the number of blows
layout(location = 1) in vec2 UV0; // in units from the middle
layout(location = 2) in vec4 Color;

layout(location = 0) out vec2 p;
layout(location = 1) out float opacity;
layout(location = 2) flat out int blowCount;

void main() {
	gl_Position = ProjMat * vec4(Position.xy, -6000.0, 1.0);
	p = UV0;
	opacity = Color.a;
	blowCount = int(round(Position.z));
}
