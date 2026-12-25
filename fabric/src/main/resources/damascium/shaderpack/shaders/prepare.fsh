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
const vec3 STARLIGHT = vec3(0.0016, 0.0027, 0.0075);

/* RENDERTARGETS: 7 */
layout(location = 0) out vec3 light;

const vec3 DAWN_LIGHT = vec3(DAWN_LIGHT_RED, DAWN_LIGHT_GREEN, DAWN_LIGHT_BLUE) / 100.0;
const vec3 NOON_LIGHT = vec3(NOON_LIGHT_RED, NOON_LIGHT_GREEN, NOON_LIGHT_BLUE) / 100.0;
const vec3 NIGHT_LIGHT = vec3(NIGHT_LIGHT_RED, NIGHT_LIGHT_GREEN, NIGHT_LIGHT_BLUE) / 100.0;
const vec3 RAIN_LIGHT = vec3(RAIN_LIGHT_RED, RAIN_LIGHT_GREEN, RAIN_LIGHT_BLUE) / 100.0;
const vec3 END_LIGHT = vec3(END_LIGHT_RED, END_LIGHT_GREEN, END_LIGHT_BLUE) / 100.0;
const vec3 DAWN_AIR = vec3(DAWN_AIR_RED, DAWN_AIR_GREEN, DAWN_AIR_BLUE) / 100.0;
const vec3 NOON_AIR = vec3(NOON_AIR_RED, NOON_AIR_GREEN, NOON_AIR_BLUE) / 100.0;
const vec3 NIGHT_AIR = vec3(NIGHT_AIR_RED, NIGHT_AIR_GREEN, NIGHT_AIR_BLUE) / 100.0;
const vec3 RAIN_AIR = vec3(RAIN_AIR_RED, RAIN_AIR_GREEN, RAIN_AIR_BLUE) / 100.0;
const vec3 NETHER_AIR = vec3(NETHER_AIR_RED, NETHER_AIR_GREEN, NETHER_AIR_BLUE) / 100.0;
const vec3 END_AIR = vec3(END_AIR_RED, END_AIR_GREEN, END_AIR_BLUE) / 100.0;

// What the player has chosen for this time of the day
vec3 chosen(vec3 dawn, vec3 noon, vec3 night, vec3 rain, vec3 sun) {
	vec3 day = mix(noon, dawn, smoothstep(0.58, 0.12, abs(sun.y)));
	return mix(mix(day, night, nightIs(sun)), rain, rainStrength);
}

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
	float late = evening(sun);
	float toSun = saturate(dot(direction, sun));
	vec3 dusk = mix(vec3(0.72, 0.56, 0.78), vec3(1.62, 0.94, 0.62), low * low);
	dusk = mix(dusk, vec3(1.75, 1.10, 0.48), square(toSun) * low);
	day = mix(day, bright * dusk, saturate(late * (0.62 + 0.38 * low)));
	// The low sun fills half of the sky with its light
	day += bright * vec3(1.5, 0.86, 0.34) * late * square(square(toSun)) * 0.9 * SUN_GLOW / 100.0;
	vec3 night = airLight(direction, -sun) * MOON * 3.0 * (0.5 + 0.125 * abs(4.0 - float(moonPhase)));
	night += STARLIGHT * (1.6 - direction.y);
	// Air close to the ground glows a bit
	night += vec3(0.0010, 0.0034, 0.0044) * low * low;
	vec3 clear = day + night * (NIGHT_BRIGHTNESS / 100.0);
	// Clouds everywhere let light through, but no color
	// They are darker at the horizon, where one looks at them from the side
	vec3 grey = luminance(clear) * mix(vec3(1.12, 1.13, 1.20), vec3(0.50, 0.49, 0.53), low) * (1.0 - 0.45 * thunderStrength);
	return mix(clear, grey, rainStrength * 0.92) * SKY_BRIGHTNESS / 100.0 * chosen(DAWN_AIR, NOON_AIR, NIGHT_AIR, RAIN_AIR, sun);
}

vec3 direct(vec3 sun) {
	vec3 from = vec3(0.0, GROUND + 300.0, 0.0);
	bool isDay = sun.y > 0.0;
	vec3 color = lightOf(from, isDay ? sun : -sun);
	// The real one would be deep red long before it sets
	color = mix(vec3(luminance(color)), color, 0.62 * WARMTH / 100.0) * mix(vec3(1.0), vec3(1.04, 0.98, 0.88), WARMTH / 100.0);
	// It stays strong while it sinks and only turns to gold. Air as thick as the real one would leave dull mornings
	vec3 golden = mix(vec3(1.0), vec3(1.55, 0.93, 0.42), smoothstep(0.80, 0.12, sun.y) * WARMTH / 100.0) * (1.72 - 0.25 * sun.y);
	color *= isDay ? golden * SUN : MOON * 4.0 * (NIGHT_BRIGHTNESS / 100.0) * (0.5 + 0.125 * abs(4.0 - float(moonPhase)));
	// When one goes down the other comes up, and their shadows change places
	return color * smoothstep(0.03, 0.12, abs(sun.y)) * (1.0 - 0.93 * rainStrength) * chosen(DAWN_LIGHT, NOON_LIGHT, NIGHT_LIGHT, RAIN_LIGHT, sun);
}

vec3 atClouds(vec3 sun) {
	vec3 from = vec3(0.0, GROUND + 2500.0, 0.0);
	vec3 bySun = lightOf(from, normalize(sun + vec3(0.0, 0.035, 0.0)));
	bySun = mix(vec3(luminance(bySun)), bySun, 0.85) * SUN * 1.15 * mix(vec3(1.0), vec3(0.95, 0.62, 0.42), evening(sun));
	vec3 byMoon = lightOf(from, -sun) * MOON * 1.7 * (NIGHT_BRIGHTNESS / 100.0) * (0.5 + 0.125 * abs(4.0 - float(moonPhase)));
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
		if (hasCeiling) {
			// Minecraft has them very dark, but it is the hue that tells one forest from the other
			vec3 hue = pow(fogColor / max(max(fogColor.r, max(fogColor.g, fogColor.b)), 0.02), vec3(1.6)) * vec3(0.95, 0.90, 1.50);
			vec3 air = (hue * 0.040 + vec3(0.007, 0.004, 0.003)) * NETHER_AIR;
			light = at.y >= 2 ? air : at.x == 0 ? vec3(0.0) : (air * 2.0 + 0.10) * NETHER_BRIGHTNESS / 100.0;
		} else {
			light = at.y >= 2 ? vec3(0.020, 0.013, 0.032) * END_AIR
				: (at.x == 0 ? vec3(0.55, 0.42, 0.75) * END_LIGHT : vec3(0.34, 0.27, 0.44) * END_AIR) * END_BRIGHTNESS / 100.0;
		}
		return;
	}
	if (at.y >= 2) {
		// Some of the lines in each picture are enough, the sun is not that fast. Only the first one needs all
		if ((at.y + frameCounter) % 8 != 0 && frameCounter > 1) {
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
		// Everything else has to wait for this one, as it looks in many directions
		if (frameCounter % 8 != 0 && frameCounter > 1) {
			discard;
		}
		steps = 8;
		vec3 sum = sky(vec3(0.0, 1.0, 0.0), sun);
		sum += sky(normalize(vec3(1.0, 0.7, 0.0)), sun) + sky(normalize(vec3(-1.0, 0.7, 0.0)), sun);
		sum += sky(normalize(vec3(0.0, 0.7, 1.0)), sun) + sky(normalize(vec3(0.0, 0.7, -1.0)), sun);
		// The red is where the sun is, the rest of the sky stays blue
		sum *= mix(vec3(1.0), vec3(0.55, 0.78, 1.05), sun.y > -0.1 ? evening(sun) : 0.0);
		// Eyes get used to the night
		light = sum / 5.0 * (1.0 + 0.45 * rainStrength) * mix(at.x == 4 ? 0.5 : 3.8, 1.0, smoothstep(-0.18, 0.06, sun.y));
#if AURORA_LIGHT > 0
		vec3 low;
		vec3 high;
		auroraColors(low, high);
		light += (low + high) * auroraTonight() * nightIs(sun) * (1.0 - rainStrength) * 0.010 * AURORA_LIGHT / 100.0;
#endif
	}
}
