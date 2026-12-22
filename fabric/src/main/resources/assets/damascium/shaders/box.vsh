// A rectangle in window pixels, y pointing down. Needs no vertex buffer.
uniform vec4 Box;
uniform vec2 Screen;

out vec2 at;

void main() {
	at = Box.xy + vec2(gl_VertexID & 1, gl_VertexID >> 1) * Box.zw;
	gl_Position = vec4(at / Screen * vec2(2.0, -2.0) + vec2(-1.0, 1.0), 0.0, 1.0);
}
