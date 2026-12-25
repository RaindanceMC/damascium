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

in vec2 uv;

/* RENDERTARGETS: 4,8 */
layout(location = 0) out vec4 cloud; // its light, and how much shines through
layout(location = 1) out float distant;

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

void main() {
	cloud = vec4(0.0, 0.0, 0.0, 1.0);
	vec3 view;
	int seen = seenAt(uv, depthtex0, 1.0, view);
	distant = seen == NOTHING ? 60000.0 : min(-view.z, 60000.0);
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
