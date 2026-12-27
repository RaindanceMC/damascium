// Water that shows the sky. See docs/proof/atmosphere.md, 3
// Asks for waves.glsl
uniform vec3 SkyAbove;
// How much of the sky it shows, and the color of the sun in there
uniform float Mirror;
uniform vec3 GlintColor;
uniform vec4 NearWave0;
uniform vec4 NearWave1;
uniform vec4 NearWave2;
#include "nightabove.glsl"
// The sea at night: how much of it glows, and where something has stirred it, with how much light is left there
uniform float SeaGlow;
uniform int StirredCount;
uniform vec4 Stirred[24];

const vec3 PLANKTON = vec3(0.05, 0.62, 0.95);

vec2 steepness(vec4 wave, vec2 from, float pixel) {
	float share = wave.w * (1.0 - smoothstep(0.2, 0.5, pixel * wave.z));
	return share == 0.0 ? vec2(0.0) : share * damascium_gradient(from * wave.z + wave.xy);
}

// How bright the plankton is
float glowing(vec3 from, float pixel) {
	float crest = damascium_level(from.xz * NearWave0.z + NearWave0.xy);
	float swell = damascium_level(from.xz * NearWave2.z + NearWave2.xy);
	float drift = smoothstep(0.55, 0.85, swell) * crest * crest * 0.55;
	float stirred = 0.0;
	for (int i = 0; i < StirredCount; i++) {
		vec3 away = from - Stirred[i].xyz;
		stirred += Stirred[i].w * exp(-dot(away, away) * 0.9);
	}
	// Single sparks, as long as a pixel is small enough for one
	float sparks = smoothstep(0.90, 1.0, damascium_level(from.xz * NearWave0.z * 16.0 + NearWave0.xy * 16.0));
	sparks *= 1.0 - smoothstep(0.03, 0.10, pixel);
	stirred = min(stirred, 1.5) * (0.35 + 0.65 * crest);
	return SeaGlow * (drift + stirred + 1.6 * sparks * (drift + stirred));
}

// color and light: of the water itself. open: how much of the sky is above it. pixel: how many blocks one is wide
vec4 mirrored(vec4 color, vec3 from, vec3 normal, float open, float pixel, vec3 fog) {
	vec3 direction = normalize(from);
	// From below it is a window
	if (normal.y < 0.5 || direction.y > 0.0) {
		return color;
	}
	vec2 steep = steepness(NearWave0, from.xz, pixel) + steepness(NearWave1, from.xz, pixel) + steepness(NearWave2, from.xz, pixel);
	vec3 surface = normalize(vec3(-steep.x, 1.0, -steep.y));
	float facing = clamp(-dot(direction, surface), 0.0, 1.0);
	float back = 1.0 - facing;
	float share = (0.03 + 0.97 * back * back * back * back * back) * Mirror * open;
	vec3 towards = reflect(direction, surface);
	towards.y = abs(towards.y);
	vec3 sky = mix(fog, SkyAbove, sqrt(towards.y)) + Glow.rgb * towardsSun(towards);
	if (Dark > 0.0) {
		sky += nightAbove(towards);
	}
	float glitter = pow(max(dot(towards, SunAt), 0.0), 350.0) * open;
	share = min(share, 1.0);
	float alpha = 1.0 - (1.0 - color.a) * (1.0 - share);
	vec3 both = mix(color.rgb * color.a, sky, share) / max(alpha, 1e-4);
	// Bright spots hide what is below them
	float bright = min(glitter, 1.0);
	if (SeaGlow > 0.0) {
		float light = glowing(from, pixel) * open;
		both += PLANKTON * light;
		bright = max(bright, min(light, 1.0));
	}
	return vec4(both + GlintColor * glitter, mix(alpha, 1.0, bright));
}
