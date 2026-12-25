// Draws the clouds made of blocks, see lib/clouds.glsl. Gives their light, and how much shines through
vec4 blockClouds(vec3 direction, float end, vec3 light, vec3 sun, float pixel) {
	float slope = abs(direction.y) < 1e-4 ? 1e-4 : direction.y;
	float a = (CLOUD_LOW - cameraPosition.y) / slope;
	float b = (CLOUD_LOW + BLOCK_HIGH - cameraPosition.y) / slope;
	float from = max(min(a, b), 0.0);
	float to = min(max(a, b), end);
	if (to <= from || from > 3600.0) {
		return vec4(0.0, 0.0, 0.0, 1.0);
	}
	// A pixel that only a part of a cloud covers gets a part of its light
	float at = from;
	float closest = 1.0;
	float hit = from;
	for (int i = 0; i < 28 && at < to; i++) {
		float free = toBlocks(cameraPosition + direction * at, frameTimeCounter);
		float part = free / (pixel * at + 0.02);
		if (part < closest) {
			closest = part;
			hit = at;
		}
		if (part < 0.02) {
			break;
		}
		at += max(free, 0.25);
	}
	float covered = saturate(1.0 - closest);
	if (covered <= 0.0) {
		return vec4(0.0, 0.0, 0.0, 1.0);
	}
	vec3 place = cameraPosition + direction * hit;
	float high = saturate((place.y - CLOUD_LOW) / BLOCK_HIGH);
	// As far as the light has to go through the cloud, first along its own way, then to the closest edge
	float before = max(-toBlocks(place + light * 5.0, frameTimeCounter), 0.0);
	float edge = max(insideBlocks(place.xz, frameTimeCounter), 0.0);
	float arrives = 0.15 + 0.85 * mix(exp(-edge * 0.16), 1.0, smoothstep(0.15, 0.9, high)) * exp(-before * 0.30);
	// The sides get less than the top, or there would be no edge between them from above
	arrives *= mix(0.72, 1.0, smoothstep(0.55, 1.0, high));
	float glow = 0.80 + 0.9 * pow(saturate(dot(direction, light)), 12.0);
	vec3 color = CLOUD_BRIGHTNESS / 100.0 * (cloudLight() * arrives * glow * 0.58 + cloudSky() * vec3(1.06, 1.0, 0.96) * (0.62 + 0.40 * high));
	float fade = exp(-hit / 1700.0);
	vec3 air = skyAt(vec3(direction.x, max(direction.y, 0.02), direction.z), sun);
	covered *= CLOUD_OPACITY / 100.0 * (1.0 - smoothstep(2200.0, 3600.0, hit));
	return vec4(mix(air, color, fade) * covered, 1.0 - covered);
}
