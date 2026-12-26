// waves.bin is a piece of a real ocean that repeats itself: slopes along x and z, height, and where crests break. It is drawn three times
// over each other, turned and at different sizes, so that nobody sees where it begins anew
uniform sampler2D waves;

struct Wave {
	vec2 slope;
	float height;
	float breaking;
};

const vec2 FIRST = vec2(0.96, 0.28);
const vec2 SECOND = vec2(0.60, -0.80);
const vec2 THIRD = vec2(-0.28, 0.96);
// How many meters wide the ocean is in each of them, and which way it goes in a second, as a part of that
const vec3 WIDE = vec3(104.0, 27.0, 9.0);
const vec2 FIRST_WAY = vec2(0.0130, 0.0070);
const vec2 SECOND_WAY = vec2(-0.0150, 0.0210);
const vec2 THIRD_WAY = vec2(0.0300, -0.0250);

vec2 turned(vec2 at, vec2 by) {
	return vec2(at.x * by.x - at.y * by.y, at.x * by.y + at.y * by.x);
}

// What is there at a place of one of them, if a pixel covers so many meters
vec4 oceanAt(vec2 world, float time, vec2 turn, float across, vec2 way, float wide) {
	return textureLod(waves, turned(world, turn) / across + time * way, log2(wide * 256.0 / across));
}

// Wide is how many meters of the water a pixel covers
Wave waveAt(vec2 world, float time, float away, float wide, float rain) {
	time *= WAVE_SPEED / 100.0;
	world *= 100.0 / WAVE_LENGTH;
	wide *= 100.0 / WAVE_LENGTH;
	vec4 a = oceanAt(world, time, FIRST, WIDE.x, FIRST_WAY, wide);
	vec4 b = oceanAt(world, time, SECOND, WIDE.y, SECOND_WAY, wide);
	float near = exp(-away / 45.0);
	vec4 c = near > 0.02 ? oceanAt(world, time, THIRD, WIDE.z, THIRD_WAY, wide) * near : vec4(0.0);
	float calm = 1.0 / (1.0 + away / (4.2 * max(FAR_WAVES, 1)));
	Wave wave;
	wave.slope = (turned(a.xy, vec2(FIRST.x, -FIRST.y)) * 0.055 * (SWELL / 100.0) + turned(b.xy, vec2(SECOND.x, -SECOND.y)) * 0.075 * (CHOP / 100.0) * (0.25 + 0.75 * calm)
		+ turned(c.xy, vec2(THIRD.x, -THIRD.y)) * 0.016 * (RIPPLES / 100.0)) * calm * (WAVES / 100.0) * (1.0 + 0.5 * rain);
	wave.height = a.z * 0.45 + b.z * 0.55;
	wave.breaking = a.w * 0.5 + b.w * 0.6;
	return wave;
}

// By how many blocks the surface itself goes up and down. Its corners are a block apart and cannot follow smaller waves. It never leaves its
// block, and never goes further than a quarter of one, which Damascium counts on when it leaves out what nobody can see
float risenAt(vec2 world, float time) {
	time *= WAVE_SPEED / 100.0;
	world *= 100.0 / WAVE_LENGTH;
	float wide = 200.0 / WAVE_LENGTH;
	float height = oceanAt(world, time, FIRST, WIDE.x, FIRST_WAY, wide).z * 0.35 * SWELL / 100.0
		+ oceanAt(world, time, SECOND, WIDE.y, SECOND_WAY, wide).z * 0.75 * CHOP / 100.0;
	height *= WAVES / 100.0;
	return clamp(0.15 * height - 0.07 * min(WAVES / 100.0, 1.0), -0.24, 0.10);
}

#if RINGS > 0
// Where something has fallen in: along x and z from the camera, since how many seconds, and how hard. None if that is 0
uniform mat4 damasciumRings0;
uniform mat4 damasciumRings1;

// Rings run away from there and get wider and weaker. Their slope along x and z, and how high they are
vec3 ringsAt(vec2 at, float wide) {
	vec3 rings = vec3(0.0);
	for (int i = 0; i < 8; i++) {
		vec4 ring = i < 4 ? damasciumRings0[i] : damasciumRings1[i - 4];
		vec2 way = at - ring.xy;
		float away = length(way);
		float front = 0.12 + 0.95 * ring.z;
		if (ring.w == 0.0 || away > front + 0.6) {
			continue;
		}
		float behind = front - away;
		// Short waves in front, longer ones after them
		float phase = behind * 13.0 / (1.0 + 0.35 * ring.z);
		float strength = smoothstep(-0.10, 0.12, behind) * exp(-square(behind / (0.75 + 0.45 * ring.z))) * exp(-0.38 * ring.z) / (1.0 + 0.22 * away);
		rings += vec3(way / max(away, 0.05) * cos(phase) * smoothstep(0.02, 0.10, away), sin(phase)) * strength * ring.w;
	}
	return rings * 0.85 * smoothstep(0.30, 0.06, wide) * RINGS / 100.0;
}
#endif

// Where waves gather the light of the sun, on what lies below
float caustics(vec2 world, float time, float deep, float wide) {
#if CAUSTICS > 0
	vec4 a = textureLod(waves, world / 13.0 + time * vec2(0.031, 0.022), log2(wide * 256.0 / 13.0));
	vec4 b = textureLod(waves, world.yx / 9.0 - time * vec2(0.027, 0.034), log2(wide * 256.0 / 9.0));
	float line = 1.0 - saturate(abs(a.z + b.z) * 0.72);
	return mix(1.0, 0.62 + 2.1 * square(line) * line, saturate(deep * 0.5) * CAUSTICS / 100.0);
#else
	return 1.0;
#endif
}

const vec3 WATER_LOST = vec3(0.46, 0.150, 0.110) * 100.0 / WATER_CLARITY;
const vec3 WATER_COLOR = vec3(0.028, 0.076, 0.094) * vec3(WATER_RED, WATER_GREEN, WATER_BLUE) / 100.0;

vec3 throughWater(float way) {
	return exp(-WATER_LOST * way);
}
