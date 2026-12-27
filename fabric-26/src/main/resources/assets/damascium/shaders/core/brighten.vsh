#version 330
#extension GL_ARB_separate_shader_objects : require

// Three corners around the whole picture. Which three of them are drawn says how much brighter it gets, in thousandths
layout(location = 0) flat out float share;

void main() {
	int corner = gl_VertexIndex % 3;
	share = float(gl_VertexIndex / 3) / 1000.0;
	gl_Position = vec4(corner == 1 ? 3.0 : -1.0, corner == 2 ? 3.0 : -1.0, 0.0, 1.0);
}
