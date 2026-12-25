// Moves the corners of plants. Neighbours move alike, so nothing tears apart
vec3 waved(vec3 world, int material, bool isTop, float open, float time, float rain) {
#ifdef WAVING_PLANTS
	time *= WIND_SPEED / 100.0;
	float strength = WIND_STRENGTH / 100.0 * open * (1.0 + 1.2 * rain);
	bool isLoose = material == LEAVES || material == HANGING;
	if (!isLoose && !(material == PLANT && isTop) && material != PLANT_TOP) {
		return world;
	}
	float gust = 0.55 + 0.45 * sin(time * 0.37 + dot(world.xz, vec2(0.031, 0.043)));
	vec3 phase = vec3(dot(world, vec3(0.61, 0.32, 0.27)), dot(world, vec3(0.33, 0.41, 0.52)), dot(world, vec3(0.29, 0.25, 0.71)));
	vec3 swing = sin(time * vec3(1.9, 2.6, 2.2) + phase * 2.0 * PI * 0.31) + 0.45 * sin(time * vec3(4.3, 3.7, 4.9) + phase * 5.1);
	vec3 most = isLoose ? vec3(0.018, 0.012, 0.018) : vec3(0.055, 0.0, 0.055);
	if (material == PLANT_TOP) {
		most *= isTop ? 1.5 : 1.0;
	}
	return world + swing * most * gust * strength;
#else
	return world;
#endif
}

// Of water and lava. Only what lies below the edge of its block is a surface
bool isSurface(vec3 world) {
	float inBlock = fract(world.y + 0.01);
	return inBlock > 0.05 && inBlock < 0.95;
}

// How far the surface of lava goes up here
float lifted(vec3 world, float time) {
	return !isSurface(world) ? 0.0 : 0.035 * sin(time * 1.3 + dot(world.xz, vec2(0.41, 0.23))) + 0.022 * sin(time * 2.1 + dot(world.xz, vec2(-0.29, 0.62))) - 0.02;
}
