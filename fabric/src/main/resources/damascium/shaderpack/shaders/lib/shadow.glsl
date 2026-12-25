#include "/lib/bend.glsl"

#if SHADOWS > 0
#ifdef IRIS_FEATURE_SEPARATE_HARDWARE_SAMPLERS
uniform sampler2D shadowtex0; // how far the light gets
uniform sampler2DShadow shadowtex0HW; // whether it gets there
#define SUN_MAP shadowtex0HW
#else
uniform sampler2DShadow shadowtex0;
#define SUN_MAP shadowtex0
#endif
uniform mat4 shadowModelView;
uniform mat4 shadowProjection;

#if SUN_RAYS > 0 && defined IRIS_FEATURE_SEPARATE_HARDWARE_SAMPLERS
// The sun is a disc, not a point. So the further away something is that throws a shadow, the wider its edge. Looks for that and says how wide
// the edge is on the map, or -1 if there is nothing. Block is how large one is on the map
float halfShadow(vec3 at, float turn, float block, float away) {
#if SUN_RAYS > 2
	const int LOOKS = 24;
#else
	const int LOOKS = 10;
#endif
	const float WIDEST = 1.4;
	float sum = 0.0;
	float count = 0.0;
	for (int i = 0; i < LOOKS; i++) {
		float angle = turn + float(i) * 2.39996;
		float out_ = (float(i) + 0.5) / float(LOOKS);
		float depth = textureLod(shadowtex0, at.xy + vec2(cos(angle), sin(angle)) * out_ * WIDEST * block, 0.0).r;
		if (depth < at.z) {
			sum += depth;
			count++;
		}
	}
	if (count == 0.0) {
		return -1.0;
	}
	float before = (at.z - sum / count) / (0.5 * FLATTER * abs(shadowProjection[2].z));
	return clamp(before * 0.028 * SHADOW_SOFTNESS / 100.0, 0.022 + 0.0006 * away, WIDEST) * block;
}
#endif

vec3 onMap(vec3 place, out float bend) {
	vec3 at = mat3(shadowModelView) * place + shadowModelView[3].xyz;
	at = vec3(shadowProjection[0].x, shadowProjection[1].y, shadowProjection[2].z) * at + shadowProjection[3].xyz;
	bend = bendAt(at.xy);
	return vec3(at.xy / bend, at.z * FLATTER) * 0.5 + 0.5;
}

float inShadowMap(float away) {
	return saturate((shadowDistance - away) / (shadowDistance * 0.12));
}

// How much light of the sun gets here, from 0 to 1. Dither turns the places it looks at, so that few of them are enough
float sunAt(vec3 scene, vec3 normal, float facing, float dither) {
	vec3 place = scene;
	float away = length(scene);
	float fade = inShadowMap(away);
	if (fade <= 0.0) {
		return 1.0;
	}
	// A bit off the surface, or it would throw a shadow on itself
	place += normal * (0.035 + 0.0035 * away) * (1.5 - facing);
	float bend;
	vec3 at = onMap(place, bend);
	float softness = (0.055 + 0.0009 * away) * float(SHADOW_SOFTNESS) / 100.0 * 0.5 / (shadowDistance * bend);
#if SUN_RAYS > 2
	const int LOOKS = 32;
#elif SUN_RAYS > 0
	const int LOOKS = 12;
#elif SHADOWS == 1
	const int LOOKS = 2;
#elif SHADOWS == 2
	const int LOOKS = 4;
#else
	const int LOOKS = 10;
#endif
	float turn = dither * 2.0 * PI;
#if SUN_RAYS > 0 && defined IRIS_FEATURE_SEPARATE_HARDWARE_SAMPLERS
	softness = halfShadow(at, turn, 0.5 / (shadowDistance * bend), away);
	if (softness < 0.0) {
		return 1.0;
	}
#endif
	float light = 0.0;
	for (int i = 0; i < LOOKS; i++) {
		// Points of a sunflower
		float angle = turn + float(i) * 2.39996;
		float out_ = sqrt((float(i) + 0.5) / float(LOOKS));
		light += texture(SUN_MAP, at + vec3(vec2(cos(angle), sin(angle)) * out_ * softness, 0.0));
	}
	return mix(1.0, light / float(LOOKS), fade);
}

// The same for water, which has no shadows with an edge: waves tear them, and what throws them is far away while the sun is low
float sunOnWater(vec3 scene, vec2 slope, float low, float dither) {
	float fade = inShadowMap(length(scene));
	if (fade <= 0.0) {
		return 1.0;
	}
	float bend;
	vec3 at = onMap(scene + vec3(slope.x, 0.0, slope.y) * 3.0 + vec3(0.0, 0.10, 0.0), bend);
	float softness = clamp(0.55 / max(low, 0.01), 0.4, 3.5) * float(SHADOW_SOFTNESS) / 100.0 * 0.5 / (shadowDistance * bend);
	const int LOOKS = SHADOWS == 1 ? 5 : SHADOWS == 2 ? 9 : 16;
	float light = 0.0;
	for (int i = 0; i < LOOKS; i++) {
		float angle = dither * 2.0 * PI + float(i) * 2.39996;
		light += texture(SUN_MAP, at + vec3(vec2(cos(angle), sin(angle)) * sqrt((float(i) + 0.5) / float(LOOKS)) * softness, 0.0));
	}
	return mix(1.0, light / float(LOOKS), fade);
}
#else
float sunAt(vec3 scene, vec3 normal, float facing, float dither) {
	return 1.0;
}

float sunOnWater(vec3 scene, vec2 slope, float low, float dither) {
	return 1.0;
}
#endif
