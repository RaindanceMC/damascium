#version 330
#extension GL_ARB_separate_shader_objects : require

// Three corners around the whole picture
layout(location = 0) out vec2 at;

void main() {
	vec2 corner = vec2(gl_VertexIndex & 1, gl_VertexIndex >> 1) * 4.0 - 1.0;
	at = corner * 0.5 + 0.5;
	gl_Position = vec4(corner, 0.0, 1.0);
}
