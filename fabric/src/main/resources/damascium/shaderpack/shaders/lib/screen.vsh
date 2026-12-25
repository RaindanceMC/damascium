#version 330 compatibility
// A picture as large as the buffer

out vec2 uv;

void main() {
	gl_Position = ftransform();
	uv = gl_MultiTexCoord0.xy;
}
