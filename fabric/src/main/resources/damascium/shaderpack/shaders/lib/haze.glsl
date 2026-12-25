// The air between the eye and what it sees
uniform float far;
#ifdef DISTANT_HORIZONS
uniform int dhRenderDistance;
#endif

float hazeAt(float away, float rain) {
	float thick = away / mix(1450.0, 420.0, rain) * HAZE / 100.0;
	return 1.0 - exp(-thick * mix(thick, sqrt(thick), rain));
}

// Where the world ends it turns into the sky
float endAt(vec3 scene) {
#ifdef DISTANT_HORIZONS
	float end = float(dhRenderDistance);
	return smoothstep(0.72 * end, 0.98 * end, length(scene.xz));
#else
	return smoothstep(0.78 * far, 0.98 * far, max(length(scene.xz), abs(scene.y)));
#endif
}

vec3 hazy(vec3 light, vec3 scene, vec3 sun, float rain) {
	float away = length(scene);
	vec3 direction = scene / max(away, 1e-4);
	vec3 air = skyAt(vec3(direction.x, max(direction.y, 0.0) * 0.5 + 0.02, direction.z), sun);
	return mix(light, air, max(hazeAt(away, rain), endAt(scene)));
}
