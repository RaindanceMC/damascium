#version 330 compatibility
#include "/lib/common.glsl"
#include "/lib/atmosphere.glsl"
#include "/lib/night.glsl"

uniform sampler2D gameLight;
uniform mat4 gbufferModelViewInverse;
uniform vec3 sunPosition;
uniform vec3 fogColor;
uniform float rainStrength;
uniform float thunderStrength;
uniform int moonPhase;
uniform int frameCounter;
uniform bool hasSkylight;
uniform bool hasCeiling;

const float SUN = 6.4 * float(SUN_BRIGHTNESS) / 100.0;
const float SKY = 5.0;
const vec3 MOON = vec3(0.50, 0.68, 1.0) * 0.085;
const vec3 STARLIGHT = vec3(0.0032, 0.0046, 0.0074);

/* RENDERTARGETS: 7 */
layout(location = 0) out vec3 light;

// 1 while the sun is low
float evening(vec3 sun) {
	return smoothstep(0.58, 0.12, abs(sun.y)) * WARMTH / 100.0;
}

vec3 sky(vec3 direction, vec3 sun) {
	// The bright rim of the horizon reaches far up, and above it the blue is a soft one
	vec3 rim = airLight(normalize(vec3(direction.x, 0.03, direction.z)), sun);
	vec3 day = airLight(direction, sun);
	day = mix(vec3(luminance(day)), day, 0.96 * BLUE_SKY / 100.0) * mix(1.0, 0.80, smoothstep(0.1, 0.5, direction.y));
	day = mix(day, rim * vec3(0.95, 0.90, 1.02), exp(-square(direction.y / 0.235))) * SUN * SKY;
	// Nicer than the truth: a horizon with a bit of violet instead of green, and evenings all over the sky
	float low = square(1.0 - saturate(direction.y));
	day *= mix(vec3(1.0), vec3(1.03, 0.95, 1.05), low * low);
	float bright = luminance(day);
	day = mix(day, bright * mix(vec3(1.50, 0.90, 0.80), vec3(1.62, 0.94, 0.56), low), saturate(evening(sun) * (0.45 + 0.50 * low)));
	vec3 night = airLight(direction, -sun) * MOON * SKY * (0.5 + 0.125 * abs(4.0 - float(moonPhase)));
	night += STARLIGHT * (1.6 - direction.y);
	vec3 clear = day + night * (NIGHT_BRIGHTNESS / 100.0);
	// Clouds everywhere let light through, but no color
	vec3 grey = luminance(clear) * vec3(0.82, 0.88, 1.0) * (0.95 - 0.45 * thunderStrength);
	return mix(clear, grey, rainStrength * 0.92) * SKY_BRIGHTNESS / 100.0;
}

vec3 direct(vec3 sun) {
	vec3 from = vec3(0.0, GROUND + 300.0, 0.0);
	bool isDay = sun.y > 0.0;
	vec3 color = lightOf(from, isDay ? sun : -sun);
	// The real one would be deep red long before it sets
	color = mix(vec3(luminance(color)), color, 0.62 * WARMTH / 100.0) * mix(vec3(1.0), vec3(1.04, 0.98, 0.88), WARMTH / 100.0);
	color *= mix(vec3(1.0), vec3(1.30, 0.86, 0.50), isDay ? evening(sun) : 0.0);
	color *= isDay ? vec3(SUN) : MOON * 9.0 * (NIGHT_BRIGHTNESS / 100.0) * (0.5 + 0.125 * abs(4.0 - float(moonPhase)));
	// When one goes down the other comes up, and their shadows change places
	return color * smoothstep(0.015, 0.11, abs(sun.y)) * (1.0 - 0.93 * rainStrength);
}

vec3 atClouds(vec3 sun) {
	vec3 from = vec3(0.0, GROUND + 2500.0, 0.0);
	vec3 bySun = lightOf(from, normalize(sun + vec3(0.0, 0.035, 0.0)));
	bySun = mix(vec3(luminance(bySun)), bySun, 0.85) * SUN * 1.15;
	vec3 byMoon = lightOf(from, -sun) * MOON * 4.2 * (NIGHT_BRIGHTNESS / 100.0) * (0.5 + 0.125 * abs(4.0 - float(moonPhase)));
	return (bySun + byMoon) * (1.0 - 0.93 * rainStrength);
}

void main() {
	ivec2 at = ivec2(gl_FragCoord.xy);
	if (at == ivec2(3, 0)) {
		// How bright the game shows a place without any light. Without help that is 0.7 at most, in the End
		vec3 dark = texelFetch(gameLight, ivec2(0), 0).rgb;
		light = vec3(smoothstep(0.76, 0.96, min(dark.r, min(dark.g, dark.b))));
		return;
	}
	vec3 sun = normalize(mat3(gbufferModelViewInverse) * sunPosition);
	if (!hasSkylight) {
		// The air of the Nether has the color of its biome, that of the End is almost black
		vec3 air = hasCeiling ? toLight(fogColor) * 0.6 + vec3(0.012, 0.007, 0.005) : vec3(0.020, 0.013, 0.032);
		light = at.y >= 2 ? air : at.x == 0 ? (hasCeiling ? vec3(0.0) : vec3(0.55, 0.42, 0.75)) : hasCeiling ? air * 2.0 + 0.10 : vec3(0.34, 0.27, 0.44);
		return;
	}
	if (at.y >= 2) {
		// A quarter of the lines in each picture is enough, the sun is not that fast
		if ((at.y + frameCounter) % 4 != 0) {
			discard;
		}
		float around = float(at.x) / 127.0 * PI;
		float height = square(float(at.y - 2) / 63.0) * PI * 0.5;
		vec2 towards = normalize(sun.xz + 1e-5);
		vec2 flat2 = towards * cos(around) + vec2(-towards.y, towards.x) * sin(around);
		light = sky(vec3(flat2 * cos(height), sin(height)).xzy, sun);
	} else if (at.x == 0) {
		light = direct(sun);
	} else if (at.x == 2) {
		light = atClouds(sun);
	} else {
		vec3 sum = sky(vec3(0.0, 1.0, 0.0), sun);
		sum += sky(normalize(vec3(1.0, 0.7, 0.0)), sun) + sky(normalize(vec3(-1.0, 0.7, 0.0)), sun);
		sum += sky(normalize(vec3(0.0, 0.7, 1.0)), sun) + sky(normalize(vec3(0.0, 0.7, -1.0)), sun);
		// Eyes get used to the night
		light = sum / 5.0 * (at.x == 4 ? 1.0 : mix(5.0, 1.0, smoothstep(-0.18, 0.06, sun.y)));
#if AURORA_LIGHT > 0
		vec3 low;
		vec3 high;
		auroraColors(low, high);
		light += (low + high) * auroraTonight() * nightIs(sun) * (1.0 - rainStrength) * 0.010 * AURORA_LIGHT / 100.0;
#endif
	}
}
