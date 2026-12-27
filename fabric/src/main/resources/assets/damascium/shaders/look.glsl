// How the player wants far terrain to look. At 100 % nothing of it changes a pixel. See docs/proof/horizon.md, 8
// How bright, how colorful, how warm, and how many blocks away the chunks end
uniform vec4 damascium_Grade;
// How much more shines through water, and how much more it reflects
uniform vec2 damascium_Water;
// Three sizes of waves: where the camera is in them, how many steps a block is, and how strong they are
uniform vec4 damascium_Wave0;
uniform vec4 damascium_Wave1;
uniform vec4 damascium_Wave2;

// From 0 where the chunks end to 1 some way behind, so that there is no edge
float damascium_farness(vec3 from) {
	return smoothstep(damascium_Grade.w, damascium_Grade.w + 128.0, length(from.xz));
}

vec3 damascium_graded(vec3 color, vec3 from) {
	if (damascium_Grade.xyz == vec3(1.0, 1.0, 0.0)) {
		return color;
	}
	vec3 gray = vec3(dot(color, vec3(0.299, 0.587, 0.114)));
	vec3 warmth = vec3(1.0 + damascium_Grade.z, 1.0, 1.0 - damascium_Grade.z);
	vec3 graded = max(mix(gray, color, damascium_Grade.y), 0.0) * damascium_Grade.x * warmth;
	return mix(color, graded, damascium_farness(from));
}

// The alpha of water
float damascium_cleared(float alpha, vec3 from) {
	float through = 1.0 - alpha;
	float more = through * damascium_Water.x;
	if (damascium_Water.x > 1.0) {
		more = max(through, min(more, 0.9));
	}
	return damascium_Water.x == 1.0 ? alpha : 1.0 - mix(through, more, damascium_farness(from));
}

// How much of a color the reflection takes
float damascium_strengthened(float part, vec3 from) {
	float more = part * damascium_Water.y;
	if (damascium_Water.y > 1.0) {
		more = max(part, min(more, 1.0));
	}
	return damascium_Water.y == 1.0 ? part : mix(part, more, damascium_farness(from));
}

#include "include/waves.glsl"

float damascium_wave(vec4 wave, vec2 along, vec2 from, float pixel) {
	return wave.w * (1.0 - smoothstep(0.2, 0.5, pixel * wave.z)) * dot(damascium_gradient(from * wave.z + wave.xy), along);
}

// By how much the waves make water brighter, where they have their share of it and a pixel is so many blocks wide
float damascium_waves(vec3 from, float pixel, float share) {
	if (damascium_Wave0.w == 0.0) {
		return 1.0;
	}
	// As in FarLook, where they go
	float light = damascium_wave(damascium_Wave0, vec2(0.8, 0.6), from.xz, pixel)
		+ damascium_wave(damascium_Wave1, vec2(0.28, 0.96), from.xz, pixel)
		+ damascium_wave(damascium_Wave2, vec2(0.96, -0.28), from.xz, pixel);
	return 1.0 + light * share;
}
