// What a surface mirrors that is as rough as this, up is where it points to there. Alpha is how much of it the blocks around are, the sky knows
// better what is behind them
vec4 mirroredAround(vec3 scene, vec3 normal, vec3 up, float rough) {
#if RAY_MIRRORS > 2
	const int LOOKS = 4;
#else
	const int LOOKS = 1;
#endif
	vec3 towards = normalize(scene);
	vec4 sum = vec4(0.0);
	for (int i = 0; i < LOOKS; i++) {
		vec2 spread = spreadAt(gl_FragCoord.xy, frameCounter * LOOKS + i);
		// Most of them go almost straight, some far aside
		vec3 bent = normalize(up + rough * sqrt(spread.x / (1.0 - 0.9 * spread.x)) * (aroundNormal(up, vec2(spread.y, spread.x)) - up));
		vec3 direction = reflect(towards, bent);
		direction = normalize(direction + normal * max(-dot(direction, normal) * 1.05, 0.0));
		vec4 found = worldMirrored(scene, normal, direction);
		sum += vec4(min(found.rgb, vec3(8.0)) * found.a, found.a);
	}
	return vec4(sum.rgb / max(sum.a, 0.001), sum.a / float(LOOKS));
}
