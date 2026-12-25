// Covers the whole picture
uniform mat4 Unproject; // from the picture to directions

out vec3 direction;

void main() {
	vec2 corner = vec2(gl_VertexID & 1, gl_VertexID >> 1) * 4.0 - 1.0;
	vec4 far = Unproject * vec4(corner, 1.0, 1.0);
	direction = far.xyz / far.w;
	gl_Position = vec4(corner, 1.0, 1.0);
}
