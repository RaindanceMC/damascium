#include "/lib/materials.glsl"

#include "/lib/torch.glsl"
#if COLORED_LIGHT > 0
vec3 torchColor = TORCH; // of the lights around, see lib/glow.glsl
#else
#define torchColor TORCH
#endif

// As the game counts it, from 0 to 1 in steps of 1/15, to how bright it is. Next to a torch much more than some blocks away
float torchLight(float level) {
	float near = square(square(level));
	return near * near * 1.6 + near * 0.55 + level * level * 0.14;
}

float openSky(float level) {
	return square(level) * (square(level) * 0.8 + 0.2);
}

// Fire is never still. Several slow waves together do not look like one
float flicker(float time) {
	return 1.0 - TORCH_FLICKER / 100.0 * (0.14 + 0.07 * sin(time * 9.1) + 0.05 * sin(time * 14.3 + 1.0) + 0.04 * sin(time * 23.7 + 2.0));
}

// Where nothing shines there still is a bit
const vec3 LEAST_LIGHT = vec3(0.017, 0.019, 0.025) * float(CAVE_BRIGHTNESS) / 100.0;

// Everything but the sun itself
vec3 lightAround(vec3 normal, vec2 levels, float occlusion, vec3 fromSky, vec3 fromSun, vec3 light) {
	float up = normal.y * 0.5 + 0.5;
	// Where there is no sky, light comes from the air itself
	float open = hasSkylight ? openSky(levels.y) : 1.0;
	// The ground gives back what falls on it, mostly to what looks down or to the side
	vec3 bounced = (fromSun * 0.10 + fromSky * 0.22) * (1.0 - 0.75 * up);
	// The side that is turned away from the sun looks at the darker half of everything
	float away = smoothstep(0.1, -0.6, dot(normal, light));
	vec3 sky = (fromSky * (0.42 + 0.58 * up) * (1.0 - 0.28 * away) + bounced * (1.0 - 0.9 * away)) * open;
	vec3 torch = torchColor * torchLight(levels.x) * (0.86 + 0.14 * abs(normal.y));
	vec3 all = (sky + LEAST_LIGHT) * mix(1.0, occlusion, 0.92 * CORNER_SHADE / 100.0) + torch * mix(1.0, occlusion, 0.7 * CORNER_SHADE / 100.0);
	return max(all, vec3(brightestDark() * (0.95 + 0.20 * normal.y) * mix(1.0, occlusion, 0.6)));
}

uniform float darknessLightFactor;

// The darkness of a warden comes in waves, which take the same from every light. Those that are weak go out
float leftInDark(vec2 levels) {
	vec2 bright = levels / (4.0 - 3.0 * levels);
	float usual = max(bright.x * 1.5, bright.y);
	return darknessLightFactor > 0.0 ? pow(saturate(usual - darknessLightFactor) / max(saturate(usual), 1e-3), 2.2) : 1.0;
}

// How much of the sun a surface catches if nothing is in the way
float facingSun(vec3 normal, vec3 light, int material) {
	float facing = dot(normal, light);
	if (material == PLANT || material == PLANT_TOP) {
		return 0.62 + 0.25 * light.y;
	}
	if (material == LEAVES || material == HANGING) {
		// Leaves shine through
		return max(facing, 0.0) * 0.98 + (material == HANGING ? 0.60 : 0.38) * saturate(facing * 0.5 + 0.7) * LEAF_GLOW / 100.0;
	}
	return max(facing, 0.0);
}
