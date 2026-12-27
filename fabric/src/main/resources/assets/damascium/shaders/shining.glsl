// What shines in the picture. A lamp and white wool in the sun have the same color, so by day only what has a clear color counts, and
// of the sky only the sun
vec3 shining(vec3 seen, bool isSky, float day) {
	float most = max(seen.r, max(seen.g, seen.b));
	float least = min(seen.r, min(seen.g, seen.b));
	float share;
	if (isSky) {
		share = 0.7 * smoothstep(0.86, 1.0, least);
	} else {
		share = smoothstep(0.70, 1.0, most) * (1.0 - day * (0.45 + 0.55 * smoothstep(0.35, 0.75, least / max(most, 0.001))));
	}
	return seen * seen * share;
}
