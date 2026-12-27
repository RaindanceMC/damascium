#version 330
#extension GL_ARB_separate_shader_objects : require

// Blended, white takes away a part of what each color lacks
layout(location = 0) flat in float share;

layout(location = 0) out vec4 fragColor;

void main() {
	fragColor = vec4(1.0, 1.0, 1.0, share);
}
