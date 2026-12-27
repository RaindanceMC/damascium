// Reads the picture of night.fsh. Asks for mood.glsl
uniform sampler2D Night;

vec3 nightAbove(vec3 direction) {
	vec3 light = textureLod(Night, direction.xz / (1.0 + direction.y) * 0.49 * vec2(1.0, -1.0) + 0.5, 0.0).rgb;
	return 1.0 - exp(-light * Dark);
}
