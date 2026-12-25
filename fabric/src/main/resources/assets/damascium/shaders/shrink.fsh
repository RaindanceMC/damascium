// Half the width, slightly blurred
uniform sampler2D Picture;
uniform vec2 Pixel;

in vec2 at;

out vec4 color;

void main() {
	vec2 place = vec2(at.x, 1.0 - at.y);
	color = vec4(0.5 * texture(Picture, place).rgb + 0.125 * (texture(Picture, place - Pixel).rgb + texture(Picture, place + Pixel).rgb
		+ texture(Picture, place + vec2(Pixel.x, -Pixel.y)).rgb + texture(Picture, place + vec2(-Pixel.x, Pixel.y)).rgb), 1.0);
}
