// waves.bin is a piece of a real ocean, 32 meters wide, that repeats itself: slopes along x and z, height, and where crests break. It is
// drawn three times over each other, turned and at different sizes, so that nobody sees where it begins anew
uniform sampler2D waves;

struct Wave {
	vec2 slope;
	float height;
	float breaking;
};

vec2 turned(vec2 at, vec2 by) {
	return vec2(at.x * by.x - at.y * by.y, at.x * by.y + at.y * by.x);
}

// Wide is how many meters of the water a pixel covers
Wave waveAt(vec2 world, float time, float away, float wide, float rain) {
	time *= WAVE_SPEED / 100.0;
	world *= 100.0 / WAVE_LENGTH;
	wide *= 100.0 / WAVE_LENGTH;
	const vec2 FIRST = vec2(0.96, 0.28);
	const vec2 SECOND = vec2(0.60, -0.80);
	const vec2 THIRD = vec2(-0.28, 0.96);
	// The long swell first, it moves fastest
	vec4 a = textureLod(waves, turned(world, FIRST) / 118.0 + time * vec2(0.0230, 0.0120), log2(wide * 256.0 / 118.0));
	vec4 b = textureLod(waves, turned(world, SECOND) / 47.0 + time * vec2(-0.0190, 0.0300), log2(wide * 256.0 / 47.0));
	float near = exp(-away / 70.0);
	vec4 c = near > 0.02 ? textureLod(waves, turned(world, THIRD) / 15.0 + time * vec2(0.0420, -0.0360), log2(wide * 256.0 / 15.0)) * near : vec4(0.0);
	float calm = 1.0 / (1.0 + away / (4.2 * max(FAR_WAVES, 1)));
	Wave wave;
	wave.slope = (turned(a.xy, vec2(FIRST.x, -FIRST.y)) * 0.050 * (SWELL / 100.0) + turned(b.xy, vec2(SECOND.x, -SECOND.y)) * 0.030 * (CHOP / 100.0) * (0.35 + 0.65 * calm)
		+ turned(c.xy, vec2(THIRD.x, -THIRD.y)) * 0.017 * (RIPPLES / 100.0)) * calm * (WAVES / 100.0) * (1.0 + 0.5 * rain);
	wave.height = a.z * 0.62 + b.z * 0.38;
	wave.breaking = a.w * 0.5 + b.w * 0.6;
	return wave;
}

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
