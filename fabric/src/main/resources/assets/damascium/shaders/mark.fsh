// A white picture with transparency, tinted
uniform vec4 Box;
uniform sampler2D Picture;
uniform vec4 Tint;

in vec2 at;

out vec4 color;

void main() {
	color = Tint * vec4(1.0, 1.0, 1.0, texture(Picture, (at - Box.xy) / Box.zw).a);
}
