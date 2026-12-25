#include "/lib/bend.glsl"

#if SHADOWS > 0
uniform sampler2DShadow shadowtex0;
uniform mat4 shadowModelView;
uniform mat4 shadowProjection;

// How much light of the sun gets here, from 0 to 1. Dither turns the places it looks at, so that few of them are enough
float sunAt(vec3 scene, vec3 normal, float facing, float dither) {
	vec3 place = scene;
	float away = length(scene);
	float fade = saturate((shadowDistance - away) / (shadowDistance * 0.12));
	if (fade <= 0.0) {
		return 1.0;
	}
	// A bit off the surface, or it would throw a shadow on itself
	place += normal * (0.035 + 0.0035 * away) * (1.5 - facing);
	vec3 at = mat3(shadowModelView) * place + shadowModelView[3].xyz;
	at = vec3(shadowProjection[0].x, shadowProjection[1].y, shadowProjection[2].z) * at + shadowProjection[3].xyz;
	float bend = bendAt(at.xy);
	at.xy /= bend;
	at.z *= FLATTER;
	at = at * 0.5 + 0.5;
	float softness = (0.055 + 0.0009 * away) * float(SHADOW_SOFTNESS) / 100.0 * 0.5 / (shadowDistance * bend);
#if SHADOWS == 1
	const int LOOKS = 2;
#elif SHADOWS == 2
	const int LOOKS = 4;
#else
	const int LOOKS = 10;
#endif
	float light = 0.0;
	float turn = dither * 2.0 * PI;
	for (int i = 0; i < LOOKS; i++) {
		// Points of a sunflower
		float angle = turn + float(i) * 2.39996;
		float out_ = sqrt((float(i) + 0.5) / float(LOOKS));
		light += texture(shadowtex0, at + vec3(vec2(cos(angle), sin(angle)) * out_ * softness, 0.0));
	}
	return mix(1.0, light / float(LOOKS), fade);
}
#else
float sunAt(vec3 scene, vec3 normal, float facing, float dither) {
	return 1.0;
}
#endif
