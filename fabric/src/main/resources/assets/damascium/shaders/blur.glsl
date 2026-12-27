// Two halves of a wide, cheap blur: one makes pictures smaller, the other one larger again

vec3 shrunk(sampler2D picture, vec2 place, vec2 pixel) {
	return 0.5 * texture(picture, place).rgb + 0.125 * (texture(picture, place - pixel).rgb + texture(picture, place + pixel).rgb
		+ texture(picture, place + vec2(pixel.x, -pixel.y)).rgb + texture(picture, place + vec2(-pixel.x, pixel.y)).rgb);
}

vec3 beside(sampler2D picture, vec2 place, float x, float y) {
	return texture(picture, place + vec2(x, y)).rgb;
}

vec3 spread(sampler2D picture, vec2 place, vec2 pixel) {
	vec2 near = 0.5 * pixel;
	return (beside(picture, place, -pixel.x, 0.0) + beside(picture, place, pixel.x, 0.0)
		+ beside(picture, place, 0.0, -pixel.y) + beside(picture, place, 0.0, pixel.y)
		+ 2.0 * (beside(picture, place, -near.x, -near.y) + beside(picture, place, near.x, -near.y)
			+ beside(picture, place, -near.x, near.y) + beside(picture, place, near.x, near.y))) / 12.0;
}
