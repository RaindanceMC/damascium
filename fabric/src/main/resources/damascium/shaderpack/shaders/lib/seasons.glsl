// Colors what grows. From 0 to 4 it is spring, summer, autumn, winter, and spring again
uniform int worldTime;

float seasonNow() {
#if SEASON == 1
	return 0.0;
#elif SEASON == 2
	return 2.0;
#elif SEASON == 3
	return 3.0;
#else
	return mod((float(worldDay) + float(worldTime) / 24000.0) / float(SEASON_DAYS), 4.0);
#endif
}

float closeTo(float season, float now) {
	float off = abs(now - season);
	return smoothstep(0.9, 0.35, min(off, 4.0 - off));
}

vec3 inSeason(vec3 paint, float green, int material, vec3 world, vec3 normal, float open) {
	if (material >= HAND) {
		return paint;
	}
	float now = seasonNow();
	float strength = SEASON_STRENGTH / 100.0;
	float bright = luminance(paint);
	bool isLeaf = material == LEAVES || material == HANGING;
	// Trees next to each other differ, and so do parts of one
	vec4 tree = textureLod(smoke, world.xz / 143.0, 0.0);
	float spot = textureLod(smoke, (world.xz + world.y * 0.7) / 37.0, 0.0).g;
	float autumn = closeTo(2.0, now) * strength * green;
	if (autumn > 0.0) {
		float ripe = saturate(tree.r * 0.75 + spot * 0.25);
		vec3 leaf = mix(vec3(1.25, 1.02, 0.16), vec3(1.75, 0.62, 0.08), smoothstep(0.20, 0.55, ripe));
		leaf = mix(leaf, vec3(1.70, 0.26, 0.10), smoothstep(0.55, 0.85, ripe));
		vec3 grass = vec3(1.25, 0.98, 0.34);
		paint = mix(paint, bright * (isLeaf ? leaf * 1.15 : grass), autumn * (isLeaf ? 0.92 : 0.60));
	}
	float spring = closeTo(0.0, now) * strength * green;
	if (spring > 0.0) {
		paint *= mix(vec3(1.0), vec3(1.16, 1.12, 0.86), spring);
		float blossom = isLeaf ? smoothstep(0.70, 0.80, tree.b) * (0.45 + 0.55 * smoothstep(0.35, 0.65, spot)) : 0.0;
		paint = mix(paint, bright * vec3(3.4, 2.1, 2.7), blossom * spring * 0.8);
	}
	float winter = closeTo(3.0, now) * strength;
	if (winter > 0.0) {
		float lies = smoothstep(0.35, 0.85, normal.y) * smoothstep(0.80, 0.95, open);
		lies = isLeaf || material == PLANT || material == PLANT_TOP ? lies * 0.55 + 0.35 * smoothstep(0.80, 0.95, open) * spot : lies;
		paint = mix(paint, mix(vec3(bright), paint, 0.35), winter * green * 0.7);
		paint = mix(paint, vec3(0.74, 0.80, 0.90) * (0.86 + 0.14 * smoothstep(0.0, 0.3, bright)), saturate(lies) * winter);
	}
	return paint;
}
