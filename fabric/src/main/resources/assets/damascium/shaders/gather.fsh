// What shines in the picture, with a quarter of its width
uniform sampler2D Picture;
uniform sampler2D Depth;
uniform vec2 Pixel; // of the picture
uniform float Day;
#include "shining.glsl"

in vec2 at;

out vec4 color;

vec3 shiningAt(vec2 place) {
	return shining(texture(Picture, place).rgb, texture(Depth, place).r == 1.0, Day);
}

void main() {
	vec2 place = vec2(at.x, 1.0 - at.y);
	color = vec4(0.25 * (shiningAt(place - Pixel) + shiningAt(place + vec2(Pixel.x, -Pixel.y))
		+ shiningAt(place + vec2(-Pixel.x, Pixel.y)) + shiningAt(place + Pixel)), 1.0);
}
