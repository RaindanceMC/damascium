// The height of a corner, 0 to 1. After 256 steps they begin again
float damascium_height(ivec2 corner) {
	uvec2 at = uvec2(corner & 255) * uvec2(1597334677u, 3812015801u);
	uint mixed = (at.x ^ at.y) * 1597334677u;
	mixed = (mixed ^ mixed >> 15) * 2891336453u;
	return float(mixed >> 8) / 16777215.0;
}

// How steep it goes up along both axes
vec2 damascium_gradient(vec2 place) {
	ivec2 corner = ivec2(floor(place));
	vec2 part = fract(place);
	vec2 soft = part * part * (3.0 - 2.0 * part);
	float a = damascium_height(corner);
	float b = damascium_height(corner + ivec2(1, 0));
	float c = damascium_height(corner + ivec2(0, 1));
	float d = damascium_height(corner + ivec2(1, 1));
	return 6.0 * part * (1.0 - part) * vec2(mix(b - a, d - c, soft.y), mix(c - a, d - b, soft.x));
}

float damascium_level(vec2 place) {
	ivec2 corner = ivec2(floor(place));
	vec2 part = fract(place);
	vec2 soft = part * part * (3.0 - 2.0 * part);
	return mix(mix(damascium_height(corner), damascium_height(corner + ivec2(1, 0)), soft.x),
		mix(damascium_height(corner + ivec2(0, 1)), damascium_height(corner + ivec2(1, 1)), soft.x), soft.y);
}
