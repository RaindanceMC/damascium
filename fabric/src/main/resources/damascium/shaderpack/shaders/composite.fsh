#version 330 compatibility
// Light in the air, with a quarter of the pixels along each side: rays through leaves, and the color of water around the eye
#include "/lib/common.glsl"
#include "/lib/space.glsl"
#include "/lib/sky.glsl"
#include "/lib/shadow.glsl"

uniform sampler2D colortex5;
uniform vec3 shadowLightPosition;
uniform float rainStrength;
uniform vec3 fogColor;
uniform int frameCounter;
uniform int isEyeInWater;
uniform ivec2 eyeBrightnessSmooth;
uniform mat4 gbufferPreviousModelView;
uniform mat4 gbufferPreviousProjection;
uniform vec3 cameraPosition;
uniform vec3 previousCameraPosition;
uniform bool hasSkylight;
uniform bool hasCeiling;
uniform float frameTimeCounter;
uniform sampler2D smoke;

in vec2 uv;

/* RENDERTARGETS: 5 */
layout(location = 0) out vec4 shafts;

#if LIGHT_SHAFTS == 1
const int PLACES_ALONG = 8;
#else
const int PLACES_ALONG = 20;
#endif

// Where this place was in the picture before, or somewhere outside of it
vec2 placeBefore(vec3 scene) {
	vec4 before = gbufferPreviousProjection * (gbufferPreviousModelView * vec4(scene + cameraPosition - previousCameraPosition, 1.0));
	return before.w > 0.0 ? before.xy / before.w * 0.5 + 0.5 : vec2(-1.0);
}

vec4 smoothed(vec3 light, vec3 scene, vec3 direction) {
	vec2 old = placeBefore(direction * min(length(scene), 60.0));
	return vec4(old == clamp(old, 0.0, 1.0) ? mix(light, sound(textureLod(colortex5, old, 0.0).rgb), 0.86) : light, 1.0);
}

#if NETHER_STORM > 0
// Smoke that is lit from below by all the lava
vec3 storm(vec3 direction, float end, float dither) {
	const int PLACES = 10;
	end = min(end, 110.0);
	vec3 sum = vec3(0.0);
	vec3 wind = vec3(frameTimeCounter * 1.7, frameTimeCounter * 0.35, frameTimeCounter * 0.6);
	for (int i = 0; i < PLACES; i++) {
		float at = end * (float(i) + dither) / float(PLACES);
		vec3 place = cameraPosition + direction * at + wind;
		// Two noises that cross each other make one with a shape in all directions
		float a = textureLod(smoke, (place.xz + place.y * vec2(0.6, -0.4)) / 210.0, 0.0).r;
		float b = textureLod(smoke, vec2(place.x * 0.7 - place.z * 0.7, place.y * 1.4) / 160.0, 0.0).g;
		float c = textureLod(smoke, (place.zx * 1.1 - place.y * vec2(0.3, 0.7)) / 61.0, 0.0).b;
		float thick = smoothstep(0.52, 0.95, a * 0.40 + b * 0.40 + c * 0.20);
		sum += thick * (0.5 + 0.5 * smoothstep(110.0, 34.0, place.y)) * exp(-at / 70.0);
	}
	return sum * end / float(PLACES) * mix(toLight(fogColor), vec3(0.55, 0.14, 0.03), 0.55) * 0.030 * NETHER_STORM / 100.0;
}
#endif

#if LIGHT_FOG > 0
#include "/lib/torch.glsl"
#include "/lib/glow.glsl"

// The air shines where there are lights
vec3 glowingAir(vec3 direction, float end, float dither) {
	const int PLACES = 16;
	end = min(end, float(LIGHT_REACH) - 8.0);
	vec3 sum = vec3(0.0);
	for (int i = 0; i < PLACES; i++) {
		float part = (float(i) + dither) / float(PLACES);
		vec3 scene = direction * end * part * part;
		vec3 glow = glowAt(scene + cameraPositionFract);
		sum += glow * glow * insideVolume(scene) * part;
	}
	return sum * (2.0 * end / float(PLACES)) * 0.08 * LIGHT_FOG / 100.0;
}
#endif

#if LIGHT_SHAFTS > 0 && SHADOWS > 0
// The sun shines between leaves and clouds
vec3 sunbeams(vec3 direction, float end, bool isSky, float dither) {
	end = min(end, shadowDistance * 0.94);
	vec3 light = normalize(mat3(gbufferModelViewInverse) * shadowLightPosition);
	float sum = 0.0;
	for (int i = 0; i < PLACES_ALONG; i++) {
		float at = end * square((float(i) + dither) / float(PLACES_ALONG));
		float part = end * (2.0 * (float(i) + 0.5)) / square(float(PLACES_ALONG));
		vec3 place = mat3(shadowModelView) * (direction * at) + shadowModelView[3].xyz;
		place = vec3(shadowProjection[0].x, shadowProjection[1].y, shadowProjection[2].z) * place + shadowProjection[3].xyz;
		place.xy /= bendAt(place.xy);
		place.z *= FLATTER;
		sum += texture(SUN_MAP, place * 0.5 + 0.5) * part;
	}
	// The colors of the sky already have the light of all the air, only shadows change something there
	if (isSky && isEyeInWater == 0) {
		sum -= end;
	}
	float c = dot(direction, light);
	float outside = float(eyeBrightnessSmooth.y) / 240.0;
	bool isWet = isEyeInWater == 1;
	// Low light has a long way through the haze near the ground
	float thick = isWet ? 0.013 : 0.00015 * (1.0 + 5.0 * square(1.0 - saturate(light.y * 1.6))) * (1.0 + 2.0 * rainStrength) * HAZE / 100.0;
	float forward = 0.22 + 1.5 * pow(saturate(c * 0.5 + 0.5), 7.0);
	float amount = sum * thick * forward * (0.35 + 0.65 * outside);
	return sunLight() * amount * (SHAFT_STRENGTH / 100.0) * (isWet ? vec3(0.16, 0.62, 0.74) : vec3(1.0));
}
#endif

void main() {
	vec3 view;
	int seen = seenAt(uv, depthtex0, 1.0, view);
	vec3 scene = toScene(view);
	vec3 direction = normalize(scene);
	float end = seen == NOTHING ? 1000.0 : length(scene);
	float dither = ditherAt(gl_FragCoord.xy, frameCounter);
	vec3 air = vec3(0.0);
#if LIGHT_FOG > 0
	air += glowingAir(direction, end, dither);
#endif
#if NETHER_STORM > 0
	if (hasCeiling && isEyeInWater == 0) {
		air += storm(direction, end, dither);
	}
#endif
#if LIGHT_SHAFTS > 0 && SHADOWS > 0
	if (hasSkylight) {
		air += sunbeams(direction, end, seen == NOTHING, dither);
	}
#endif
	shafts = smoothed(air, scene, direction);
}
