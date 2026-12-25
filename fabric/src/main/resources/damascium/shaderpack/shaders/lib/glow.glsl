// Smooth between the large pixels of a smaller picture
vec3 softLook(sampler2D picture, vec2 place, float level) {
	vec2 size = vec2(textureSize(picture, int(level)));
	vec2 at = place * size + 0.5;
	vec2 f = fract(at);
	at = (floor(at) + f * f * (3.0 - 2.0 * f) - 0.5) / size;
	return textureLod(picture, at, level).rgb;
}
