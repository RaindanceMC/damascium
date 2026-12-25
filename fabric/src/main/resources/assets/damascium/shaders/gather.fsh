// What shines in the picture, with a quarter of its width. A lamp and white wool in the sun have the same color, so by day
// only what has a clear color counts, and of the sky only the sun
uniform sampler2D Picture;
uniform sampler2D Depth;
uniform vec2 Pixel; // of the picture
uniform float Day;

in vec2 at;

out vec4 color;

vec3 shining(vec2 place) {
	vec3 seen = texture(Picture, place).rgb;
	float most = max(seen.r, max(seen.g, seen.b));
	float least = min(seen.r, min(seen.g, seen.b));
	float share;
	if (texture(Depth, place).r == 1.0) {
		share = 0.7 * smoothstep(0.86, 1.0, least);
	} else {
		share = smoothstep(0.70, 1.0, most) * (1.0 - Day * (0.45 + 0.55 * smoothstep(0.35, 0.75, least / max(most, 0.001))));
	}
	return seen * seen * share;
}

void main() {
	vec2 place = vec2(at.x, 1.0 - at.y);
	color = vec4(0.25 * (shining(place - Pixel) + shining(place + vec2(Pixel.x, -Pixel.y)) + shining(place + vec2(-Pixel.x, Pixel.y))
		+ shining(place + Pixel)), 1.0);
}
