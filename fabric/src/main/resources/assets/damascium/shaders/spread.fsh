// Twice the width, blurred, to be added to what is there
uniform sampler2D Picture;
uniform vec2 Pixel;

in vec2 at;

out vec4 color;

vec3 read(float x, float y) {
	return texture(Picture, vec2(at.x, 1.0 - at.y) + vec2(x, y) * Pixel).rgb;
}

void main() {
	color = vec4((read(-1.0, 0.0) + read(1.0, 0.0) + read(0.0, -1.0) + read(0.0, 1.0)
		+ 2.0 * (read(-0.5, -0.5) + read(0.5, -0.5) + read(-0.5, 0.5) + read(0.5, 0.5))) / 12.0, 1.0);
}
