#version 330 compatibility
// Light in the air, with a quarter of the pixels along each side: rays through leaves, and the color of water around the eye
#include "/lib/common.glsl"
#include "/lib/space.glsl"
#include "/lib/sky.glsl"
#include "/lib/shadow.glsl"

uniform sampler2D colortex5;
uniform vec3 shadowLightPosition;
uniform float rainStrength;
uniform int frameCounter;
uniform int isEyeInWater;
uniform ivec2 eyeBrightnessSmooth;
uniform mat4 gbufferPreviousModelView;
uniform mat4 gbufferPreviousProjection;
uniform vec3 cameraPosition;
uniform vec3 previousCameraPosition;
uniform bool hasSkylight;

in vec2 uv;

/* RENDERTARGETS: 5 */
layout(location = 0) out vec4 shafts;

#if LIGHT_SHAFTS == 1
const int PLACES_ALONG = 8;
#else
const int PLACES_ALONG = 20;
#endif

void main() {
	shafts = vec4(0.0);
#if LIGHT_SHAFTS > 0 && SHADOWS > 0
	if (!hasSkylight) {
		return;
	}
	vec3 view;
	int seen = seenAt(uv, depthtex0, 1.0, view);
	vec3 scene = toScene(view);
	vec3 direction = normalize(scene);
	float end = min(seen == NOTHING ? shadowDistance : length(scene), shadowDistance * 0.94);
	vec3 light = normalize(mat3(gbufferModelViewInverse) * shadowLightPosition);
	float dither = ditherAt(gl_FragCoord.xy, frameCounter);
	float sum = 0.0;
	for (int i = 0; i < PLACES_ALONG; i++) {
		float at = end * square((float(i) + dither) / float(PLACES_ALONG));
		float part = end * (2.0 * (float(i) + 0.5)) / square(float(PLACES_ALONG));
		vec3 place = mat3(shadowModelView) * (direction * at) + shadowModelView[3].xyz;
		place = vec3(shadowProjection[0].x, shadowProjection[1].y, shadowProjection[2].z) * place + shadowProjection[3].xyz;
		place.xy /= bendAt(place.xy);
		place.z *= FLATTER;
		sum += texture(shadowtex0, place * 0.5 + 0.5) * part;
	}
	float c = dot(direction, light);
	float outside = float(eyeBrightnessSmooth.y) / 240.0;
	bool isWet = isEyeInWater == 1;
	// Low light has a long way through the haze near the ground
	float thick = isWet ? 0.020 : 0.00042 * (1.0 + 5.0 * square(1.0 - saturate(light.y * 1.6))) * (1.0 + 2.0 * rainStrength) * HAZE / 100.0;
	float forward = 0.22 + 1.5 * pow(saturate(c * 0.5 + 0.5), 7.0);
	float amount = sum * thick * forward * (0.35 + 0.65 * outside);
	vec3 color = sunLight() * amount * (SHAFT_STRENGTH / 100.0) * (isWet ? vec3(0.16, 0.62, 0.74) : vec3(1.0));
	// The pictures before make it smooth
	vec3 far_ = direction * min(length(scene), 60.0) + cameraPosition - previousCameraPosition;
	vec4 before = gbufferPreviousProjection * (gbufferPreviousModelView * vec4(far_, 1.0));
	vec2 old = before.xy / before.w * 0.5 + 0.5;
	if (before.w > 0.0 && old == clamp(old, 0.0, 1.0)) {
		color = mix(color, textureLod(colortex5, old, 0.0).rgb, 0.86);
	}
	shafts = vec4(color, 1.0);
#endif
}
