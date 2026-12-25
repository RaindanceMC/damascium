#version 330 compatibility
// Clouds and distances, with half as many pixels along each side
#include "/lib/common.glsl"
#include "/lib/space.glsl"
#include "/lib/sky.glsl"
#include "/lib/clouds.glsl"

uniform vec3 shadowLightPosition;
uniform vec3 sunPosition;
uniform vec3 cameraPosition;
uniform float frameTimeCounter;
uniform float rainStrength;
uniform int frameCounter;
uniform sampler2D colortex1;
uniform mat4 gbufferProjection;
uniform mat4 gbufferModelView;

in vec2 uv;

/* RENDERTARGETS: 4,8 */
layout(location = 0) out vec4 cloud; // its light, and how much shines through
layout(location = 1) out vec2 distant;

#if CLOUDS == 1
const int CLOUD_STEPS = 6;
#elif CLOUDS == 2
const int CLOUD_STEPS = 12;
#else
const int CLOUD_STEPS = 28;
#endif

float densityAt(vec3 at, out float height) {
	height = (at.y - CLOUD_LOW) / CLOUD_THICK;
	float cover = cloudCover(at.xz, frameTimeCounter, rainStrength);
	if (cover <= 0.0) {
		return 0.0;
	}
	// Flat below, round above, and higher in the middle than at the edge
	float top = saturate(cover * 3.4 + 0.12);
	float shape = cover * 2.6 * smoothstep(0.0, 0.10, height) - square(saturate(height / top)) * 0.55;
	// Two pictures that cross each other, one lies and one stands. A single one would draw pillars
	vec2 wind = vec2(cloudWind(frameTimeCounter) * 2.0, 0.0);
	vec4 lying = textureLod(clouds, (at.xz + at.y * vec2(0.45, -0.3)) * CLOUD_SIZE * 5.0 + wind, 0.0);
	float standing = textureLod(clouds, vec2(at.x * 0.8 + at.z * 0.6, at.y * 1.3) * CLOUD_SIZE * 7.0 + wind, 0.0).g;
	shape -= (1.0 - lying.g * 0.5 - standing * 0.5) * 0.34 * (0.4 + height) + (1.0 - lying.b) * 0.06;
	return saturate(shape * 3.6);
}

#if AMBIENT_OCCLUSION > 0
// How much of the light from around arrives in a corner (after McGuire et al. 2012, Scalable Ambient Obscurance)
float openAt(vec3 view, vec3 normal) {
	const int LOOKS = AMBIENT_OCCLUSION == 1 ? 6 : 14;
	const float REACH = 0.9;
	vec2 wide = vec2(gbufferProjection[0].x, gbufferProjection[1].y) * 0.5 * min(REACH / -view.z, 0.35);
	float turn = ditherAt(gl_FragCoord.xy, frameCounter) * 2.0 * PI;
	float between = ditherAt(gl_FragCoord.yx + 31.7, frameCounter);
	float sum = 0.0;
	for (int i = 0; i < LOOKS; i++) {
		float out_ = (float(i) + between) / float(LOOKS);
		float angle = turn + float(i) * 2.39996;
		vec2 at = uv + vec2(cos(angle), sin(angle)) * out_ * wide;
		vec3 off = toView(at, texelFetch(depthtex0, ivec2(at * vec2(textureSize(depthtex0, 0))), 0).r, gbufferProjectionInverse) - view;
		float away = dot(off, off);
		sum += max(dot(off, normal) - 0.012 * -view.z - 0.02, 0.0) / (away + 0.03) * square(saturate(1.0 - away / square(REACH))) * REACH;
	}
	return saturate(1.0 - 2.2 * sum / float(LOOKS));
}
#endif

void main() {
	cloud = vec4(0.0, 0.0, 0.0, 1.0);
	vec3 view;
	int seen = seenAt(uv, depthtex0, 1.0, view);
	distant = vec2(seen == NOTHING ? 60000.0 : min(-view.z, 60000.0), 1.0);
#if AMBIENT_OCCLUSION > 0
	if (seen == NEAR && view.z > -80.0) {
		vec3 normal = unpackNormal(texelFetch(colortex1, ivec2(uv * vec2(textureSize(colortex1, 0))), 0).y);
		distant.y = mix(openAt(view, mat3(gbufferModelView) * normal), 1.0, smoothstep(50.0, 80.0, -view.z));
	}
#endif
#if CLOUDS > 0 && CLOUD_STYLE == 1
	vec3 scene = toScene(view);
	vec3 direction = normalize(scene);
	float end = seen == NOTHING ? 6000.0 : length(scene);
	float above = CLOUD_LOW - cameraPosition.y;
	// Where the way through the layer begins and ends
	float slope = abs(direction.y) < 1e-4 ? 1e-4 : direction.y;
	float a = above / slope;
	float b = (above + CLOUD_THICK) / slope;
	float from = max(min(a, b), 0.0);
	float to = min(max(a, b), end);
	if (to <= from || from > 5000.0) {
		return;
	}
	to = min(to, from + 420.0);
	vec3 light = normalize(mat3(gbufferModelViewInverse) * shadowLightPosition);
	vec3 sun = normalize(mat3(gbufferModelViewInverse) * sunPosition);
	vec3 straight = cloudLight();
	vec3 around = cloudSky();
	float facing = dot(direction, light);
	// Clouds send most of the light onwards, so their edges glow in front of the sun
	float glow = 0.62 + 0.38 * square(facing * 0.5 + 0.5) + 1.7 * pow(saturate(facing), 24.0);
	float part = (to - from) / float(CLOUD_STEPS);
	float at = from + part * ditherAt(gl_FragCoord.xy, frameCounter);
	float left = 1.0;
	vec3 sum = vec3(0.0);
	for (int i = 0; i < CLOUD_STEPS && left > 0.03; i++, at += part) {
		vec3 place = cameraPosition + direction * at;
		float height;
		float density = densityAt(place, height);
		if (density <= 0.0) {
			continue;
		}
		float other;
		float before = densityAt(place + light * 13.0, other);
#if CLOUDS > 2
		before += densityAt(place + light * 30.0, other) * 1.4;
#endif
		float arrives = exp(-before * 1.5) * (0.55 + 0.45 * height);
		// Little light comes out of the edge that is seen first, more once it has bounced around
		float powder = 1.0 - 0.45 * exp(-density * 3.0);
		vec3 color = CLOUD_BRIGHTNESS / 100.0 * (straight * arrives * powder * glow * 0.78 + around * (0.50 + 0.55 * height));
		float passes = exp(-density * part * 0.085 * CLOUD_OPACITY / 95.0);
		sum += left * (1.0 - passes) * color;
		left *= passes;
	}
	// Far away they become part of the sky
	float fade = exp(-from / 1500.0) * (1.0 - smoothstep(2600.0, 5000.0, from));
	vec3 air = skyAt(vec3(direction.x, max(direction.y, 0.02), direction.z), sun);
	cloud = vec4(mix(air * (1.0 - left), sum, fade), left);
	cloud = mix(vec4(0.0, 0.0, 0.0, 1.0), cloud, 1.0 - smoothstep(3200.0, 5000.0, from));
#endif
}
