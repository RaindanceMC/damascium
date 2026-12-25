// Reads the picture of night.fsh
uniform sampler2D Night;
// How dark it is, 0 while nothing of that is to be seen
uniform float Dark;

vec3 nightAbove(vec3 direction) {
	vec3 light = textureLod(Night, direction.xz / (1.0 + direction.y) * 0.49 * vec2(1.0, -1.0) + 0.5, 0.0).rgb;
	return 1.0 - exp(-light * Dark);
}
