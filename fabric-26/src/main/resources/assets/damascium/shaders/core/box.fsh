#version 330
#extension GL_ARB_separate_shader_objects : require

// Fills a rectangle with round corners and draws its edge, both smooth
layout(location = 0) in vec2 at;
layout(location = 1) in vec4 fill;
layout(location = 2) flat in vec4 edgeColor;
layout(location = 3) flat in vec4 shape; // half its size, the radius and how wide the edge is

layout(location = 0) out vec4 fragColor;

void main() {
	vec2 corner = abs(at) - shape.xy + shape.z;
	float distance = length(max(corner, 0.0)) + min(max(corner.x, corner.y), 0.0) - shape.z;
	float inside = clamp(0.5 - distance, 0.0, 1.0);
	float edge = shape.w > 0.0 ? clamp(0.5 + distance + shape.w, 0.0, 1.0) : 0.0;
	fragColor = mix(fill, edgeColor, edge);
	fragColor.a *= inside;
}
