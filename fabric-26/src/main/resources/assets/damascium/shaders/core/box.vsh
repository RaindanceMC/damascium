#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:projection.glsl>

// Everything a box needs fits into the corners of a mob, which every version of Minecraft can write. See InterfacePainter
layout(location = 0) in vec3 Position; // and the radius
layout(location = 1) in vec4 Color;
layout(location = 2) in vec2 UV0; // from the middle of the box, in window pixels
layout(location = 3) in ivec2 UV1; // its size
layout(location = 4) in ivec2 UV2; // the colour of its edge
layout(location = 5) in vec3 Normal; // how wide the edge is

layout(location = 0) out vec2 at;
layout(location = 1) out vec4 fill;
layout(location = 2) flat out vec4 edgeColor;
layout(location = 3) flat out vec4 shape;

void main() {
	gl_Position = ProjMat * vec4(Position.xy, -6000.0, 1.0);
	at = UV0;
	fill = Color;
	uvec2 color = uvec2(UV2) & 0xFFFFu;
	edgeColor = vec4(color.y & 0xFFu, color.x >> 8, color.x & 0xFFu, color.y >> 8) / 255.0;
	shape = vec4(vec2(UV1) * 0.5, Position.z, round(Normal.x * 127.0));
}
