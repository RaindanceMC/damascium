// How sunlight is scattered on its way through the air: by its molecules, which are blue, by haze, and what ozone takes out of it. The numbers
// are those of the real atmosphere, in meters
const float GROUND = 6371e3;
const float AIR_END = 6451e3;
const vec3 AIR = vec3(5.802, 13.558, 33.1) * 1e-6;
const float DUST = 4.0e-6;
const float DUST_LOST = 4.4e-6;
const vec3 OZONE = vec3(0.65, 1.881, 0.085) * 1e-6;
// Fewer are enough where many directions are mixed
int steps = 20;
const int STEPS_TO_SUN = 6;

// From a point inside of a sphere around the origin to its surface
float wayOut(vec3 from, vec3 direction, float radius) {
	float along = dot(from, direction);
	return sqrt(max(along * along + radius * radius - dot(from, from), 0.0)) - along;
}

vec3 densityAt(vec3 at) {
	float height = length(at) - GROUND;
	return vec3(exp(-height / 8000.0), exp(-height / 1200.0), max(1.0 - abs(height - 25000.0) / 15000.0, 0.0));
}

vec3 leftAfter(vec3 passed) {
	return exp(-AIR * passed.x - DUST_LOST * passed.y - OZONE * passed.z);
}

// How much of its light arrives here
vec3 lightOf(vec3 from, vec3 sun) {
	float along = dot(from, sun);
	float below = along < 0.0 ? sqrt(max(dot(from, from) - along * along, 0.0)) - GROUND : 1.0;
	// The sun is no point, it sets slowly
	float isUp = smoothstep(-9000.0, 9000.0, below);
	float part = wayOut(from, sun, AIR_END) / float(STEPS_TO_SUN);
	vec3 passed = vec3(0.0);
	for (int i = 0; i < STEPS_TO_SUN; i++) {
		passed += densityAt(from + sun * part * (float(i) + 0.5)) * part;
	}
	return leftAfter(passed) * isUp;
}

// What the air sends to the eye from this direction, for a sun of brightness 1
vec3 airLight(vec3 direction, vec3 sun) {
	vec3 eye = vec3(0.0, GROUND + 300.0, 0.0);
	float way = wayOut(eye, direction, AIR_END);
	float c = dot(direction, sun);
	float byAir = 0.0597 * (1.0 + c * c);
	const float G = 0.76;
	float byDust = 0.1194 * (1.0 - G * G) * (1.0 + c * c) / ((2.0 + G * G) * pow(1.0 + G * G - 2.0 * G * c, 1.5));
	vec3 light = vec3(0.0);
	vec3 passed = vec3(0.0);
	float last = 0.0;
	for (int i = 0; i < steps; i++) {
		// Short steps where the air is thick
		float next = way * square((float(i) + 1.0) / float(steps));
		float part = next - last;
		vec3 at = eye + direction * (last + 0.5 * part);
		vec3 density = densityAt(at) * part;
		vec3 left = leftAfter(passed + 0.5 * density);
		passed += density;
		vec3 arriving = lightOf(at, sun);
		light += left * arriving * (AIR * density.x * byAir + DUST * density.y * byDust);
		// Light that was scattered before comes from everywhere
		light += left * sqrt(arriving) * (AIR * density.x + DUST * density.y) * 0.035;
		last = next;
	}
	return light;
}
