// Northern lights and the Milky Way. Both are soft and move slowly, so prepare1.fsh draws them into a small picture, a bit of it at a time.
// It shows the sky as seen when lying on the ground: straight up is in the middle, the horizon is the rim of a disc
uniform sampler2D colortex9;
uniform int worldDay;
uniform float snowy;

const float DISC = 0.5 - 1.5 / 512.0;
// What the sky turns around
const vec3 POLE = vec3(0.0, sin(radians(sunPathRotation)), cos(radians(sunPathRotation)));

float random(float number) {
	return fract(sin(number * 127.1 + 3.7) * 43758.5453);
}

float random(vec2 cell) {
	return fract(sin(dot(cell, vec2(127.1, 311.7))) * 43758.5453);
}

vec3 nightAt(vec3 direction) {
	return textureLod(colortex9, direction.xz / (1.0 + max(direction.y, 0.0)) * DISC + 0.5, 0.0).rgb;
}

float nightIs(vec3 sun) {
	return smoothstep(0.02, -0.16, sun.y);
}

// Turns with the stars: towards the sun, towards where it goes, towards the pole
vec3 toStars(vec3 direction, vec3 sun) {
	return vec3(dot(direction, sun), dot(direction, cross(POLE, sun)), dot(direction, POLE));
}

const vec3 MILKY_WAY_POLE = vec3(0.520, 0.370, 0.770);

// How far a place among the stars is from the middle of the Milky Way
float besideMilkyWay(vec3 star) {
	return dot(star, MILKY_WAY_POLE);
}

float auroraTonight() {
	float day = float(worldDay % 997);
	float here = AURORA_PLACE == 0 ? 1.0 : snowy;
	return random(day) <= AURORA_NIGHTS / 100.0 ? AURORA / 100.0 * (0.65 + 0.6 * random(day + 0.5)) * here : 0.0;
}

void auroraColors(out vec3 low, out vec3 high) {
	int colors = AURORA_COLORS < 3 ? AURORA_COLORS : int(random(float(worldDay % 997) + 0.25) * 2.99);
	low = colors == 0 ? vec3(0.10, 0.78, 0.68) : colors == 1 ? vec3(0.18, 0.90, 0.20) : vec3(0.12, 0.42, 1.00);
	high = colors == 0 ? vec3(0.40, 0.16, 0.92) : colors == 1 ? vec3(0.85, 0.10, 0.16) : vec3(0.90, 0.18, 0.58);
}
