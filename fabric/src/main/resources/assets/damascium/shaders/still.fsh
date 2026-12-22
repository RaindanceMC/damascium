// A picture that covers the box without being distorted, leaning to the left where the menu is
uniform vec4 Box;
uniform sampler2D Picture;
uniform float Shade;

in vec2 at;

out vec4 color;

void main() {
	vec2 size = vec2(textureSize(Picture, 0));
	vec2 share = (at - Box.xy) / Box.zw;
	float zoom = max(Box.z / size.x, Box.w / size.y);
	vec2 from = (share - 0.5) * Box.zw / zoom / size + 0.5;
	color = vec4(texture(Picture, vec2(from.x, 1.0 - from.y)).rgb * Shade, 1.0);
}
