// The air between the eye and what it sees
uniform float far;
uniform ivec2 eyeBrightnessSmooth;
#ifdef DISTANT_HORIZONS
uniform int dhRenderDistance;
#endif

// Around sunrise and sunset the air is thick with golden light
float hazeAt(float away, float rain, vec3 sun) {
	float golden = 1.0 + 1.1 * smoothstep(-0.02, 0.10, sun.y) * smoothstep(0.46, 0.16, sun.y) * WARMTH / 100.0;
	float thick = away * (HAZE / 100.0 / 1450.0 * golden + rain * RAIN_HAZE / 100.0 / 590.0);
	thick *= mix(thick, sqrt(thick), rain);
	return 1.0 - exp(-thick - (hasCeiling ? square(away / 170.0) * NETHER_MIST / 100.0 : 0.0));
}

// Where the world ends it turns into the sky
float endAt(vec3 scene) {
#ifndef BORDER_HAZE
	return 0.0;
#else
#ifdef DISTANT_HORIZONS
	float end = float(dhRenderDistance);
	return smoothstep(0.72 * end, 0.98 * end, length(scene.xz));
#else
	return smoothstep(0.78 * far, 0.98 * far, max(length(scene.xz), abs(scene.y)));
#endif
#endif
}

// Mist that lies on the water and in the valleys while the sun comes up. It gets thinner with every meter it is higher
float mistAt(vec3 scene, float away, vec3 sun) {
	float early = smoothstep(0.0, 0.35, sun.x) * smoothstep(-0.16, 0.0, sun.y) * smoothstep(0.55, 0.12, sun.y);
	if (early <= 0.0 || !hasSkylight) {
		return 0.0;
	}
	const float HIGH = 9.0;
	float from = (cameraPosition.y - 64.0) / HIGH;
	float rise = scene.y / HIGH;
	// Each end for itself, high above the ground one of them alone is more than a number can hold
	float here = exp(min(-from, 80.0));
	float along = abs(rise) < 0.01 ? here : (here - exp(min(-from - rise, 80.0))) / rise;
	return 1.0 - exp(-min(along, 4.0) * away * 0.0018 * early * MORNING_MIST / 100.0);
}

vec3 hazy(vec3 light, vec3 scene, vec3 sun, float rain) {
	float away = length(scene);
	vec3 direction = scene / max(away, 1e-4);
	vec3 air = skyAt(direction, sun);
#if MORNING_MIST > 0
	light = mix(light, air * 0.92, mistAt(scene, away, sun));
#endif
#if CAVE_MIST > 0
	if (hasSkylight) {
		float inside = 1.0 - smoothstep(0.0, 0.35, float(eyeBrightnessSmooth.y) / 240.0);
		light = mix(light, LEAST_LIGHT * 0.7, inside * (1.0 - exp(-square(away / 110.0) * CAVE_MIST / 50.0)));
	}
#endif
	return mix(light, air, max(hazeAt(away, rain, sun), endAt(scene)));
}
