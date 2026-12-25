// Clouds of ice, far above all others: long fibres that the wind has pulled apart. Their light in rgb, and how much of the sky they cover
vec4 veil(vec3 direction, vec3 light, vec3 sun, float time, float rain) {
	if (direction.y < 0.03) {
		return vec4(0.0);
	}
	vec2 at = direction.xz / (direction.y + 0.10) + vec2(time * 0.00016 * CLOUD_SPEED / 100.0, 0.0);
	// The fibres do not run straight
	float bend = textureLod(smoke, at * 0.043, 0.0).a;
	at = vec2(at.x * 0.94 - at.y * 0.34, at.x * 0.34 + at.y * 0.94);
	at.y += bend * 0.35;
	float wide = textureLod(smoke, at * vec2(0.055, 0.115), 0.0).r;
	float fibres = textureLod(smoke, at * vec2(0.13, 0.62) + 0.37, 0.0).g;
	float fine = textureLod(smoke, at * vec2(0.36, 1.90) + 0.71, 0.0).b;
	float cover = smoothstep(0.42, 1.0, wide) * (0.30 + 0.70 * smoothstep(0.25, 0.95, fibres * 0.62 + fine * 0.38));
	cover *= smoothstep(0.03, 0.22, direction.y) * 0.50 * HIGH_CLOUDS / 100.0 * (1.0 - rain) * (1.0 - 0.85 * nightIs(sun));
	float facing = saturate(dot(direction, light));
	vec3 color = cloudSky() * 1.1 + cloudLight() * (0.42 + 1.1 * pow(facing, 10.0));
	return vec4(color, saturate(cover));
}
