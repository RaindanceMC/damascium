// Northern lights. They are soft and move slowly, so they are drawn into a small picture, a bit of it at a time.
// It shows the sky as seen when lying on the ground: straight up is in the middle, the horizon is the rim of a disc
uniform sampler2D Smoke;

const float DISC = 0.49;
const int PLACES = 24;

float random(float number) {
	return fract(sin(number * 127.1 + 3.7) * 43758.5453);
}

// The mipmap whose noise has no details any more
const float SOFT = 4.0;

// Curtains of light that hang in the sky, made of columns. Heights and distances are counted in heights of their lower edge
vec3 aurora(vec3 direction, float dither, float night, float seconds) {
	const float COLUMNS = 7.5;
	const float TOP = 1.4;
	vec2 tonight = vec2(random(night + 0.7), random(night + 0.9));
	vec2 way = direction.xz / max(direction.y, 0.02);
	const vec3 low = vec3(0.10, 0.70, 0.62);
	const vec3 high = vec3(0.26, 0.08, 0.80);
	vec3 sum = vec3(0.0);
	for (int i = 0; i < PLACES; i++) {
		// Close steps at the lower edge, which is the sharpest
		float part = (float(i) + dither) / float(PLACES);
		float above = TOP * part * part;
		// One flows into the next, or the edges of all columns to the north would be one line up to the zenith
		vec2 place = way * (1.0 + above) * COLUMNS;
		vec2 column = (floor(place) + smoothstep(0.0, 1.0, fract(place))) / COLUMNS;
		// A curtain hangs where wide, soft noise crosses its middle
		vec2 fold = textureLod(Smoke, column * 0.030 + tonight + seconds * vec2(0.0005, 0.0003), SOFT).rg - 0.5;
		float field = textureLod(Smoke, column * 0.032 + fold * 0.13 + tonight.yx + seconds * vec2(0.0004, -0.0003), SOFT).b - 0.5;
		float curtain = clamp(1.0 - abs(field) / 0.028, 0.0, 1.0);
		if (curtain <= 0.0) {
			continue;
		}
		float lit = 0.12 + 0.88 * smoothstep(0.3, 0.7, textureLod(Smoke, column * 0.035 - tonight.yx - seconds * vec2(0.0009, 0.0), SOFT).a);
		float ray = smoothstep(0.1, 0.9, textureLod(Smoke, column * 0.83 + seconds * vec2(0.0023, -0.0017), 0.0).r);
		float veil = exp(-above * mix(5.0, 2.2, ray)) * smoothstep(0.0, 0.35, above);
		sum += (low * exp(-above * 10.0) * 2.2 + high * veil) * (curtain * lit * (0.2 + 1.1 * ray) * part);
	}
	// Far away the air is in front of them
	return sum * (2.0 * TOP * 5.0 / float(PLACES)) * exp(-length(way) * 0.13) * smoothstep(0.03, 0.16, direction.y);
}

// at: in the picture, with straight up in the middle. pixel: the same as a whole number. turn: counts pictures. night: stays the same
// for one of them. False for a pixel that has to wait for another turn
bool isPainted(vec2 at, vec2 pixel, int turn, float night, float seconds, out vec3 light) {
	light = vec3(0.0);
	ivec2 block = ivec2(pixel) / 2 % 2;
	vec2 disc = (at - 0.5) / DISC;
	float rim = dot(disc, disc);
	if (block.x + block.y * 2 != turn % 4 || rim > 1.05) {
		return false;
	}
	vec3 direction = vec3(disc * 2.0, 1.0 - rim).xzy / (1.0 + rim);
	vec2 shifted = pixel + 5.588238 * float(turn / 4 & 63);
	float dither = fract(52.9829189 * fract(dot(shifted, vec2(0.06711056, 0.00583715))));
	light = aurora(direction, dither, night, seconds);
	return true;
}
