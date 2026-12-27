#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:projection.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec2 UV0;
layout(location = 2) in vec4 Color;

layout(location = 0) out vec2 place;
layout(location = 1) flat out vec3 shade;

void main() {
	gl_Position = ProjMat * vec4(Position.xy, -6000.0, 1.0);
	place = UV0;
	shade = Color.rgb;
}
