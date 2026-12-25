// Spreads the light of rays over neighbours on the same surface. Several times in a row, each time twice as far, that is a wide and smooth
// circle. Where the light of many pictures is together already it hardly does anything
// FROM, TO, REACH, and KEEPS where the next picture shall find it
#include "/lib/common.glsl"
#include "/lib/space.glsl"
#include "/lib/raypixels.glsl"

layout(local_size_x = 8, local_size_y = 8) in;
#if RAY_LIGHT == 1
const vec2 workGroupsRender = vec2(0.5, 0.5);
#else
const vec2 workGroupsRender = vec2(1.0, 1.0);
#endif

uniform sampler2D FROM;
uniform sampler2D colortex1;
layout(rgba16f) uniform writeonly image2D TO;
#ifdef KEEPS
layout(rgba16f) uniform writeonly image2D raysOld;
layout(r32ui) uniform writeonly uimage2D rayPlaces;
#endif

ivec2 size;

vec3 sceneAt(ivec2 pixel, out bool isThere) {
	ivec2 full = min(pixel * RAY_PIXEL, size - 1);
	float depth = texelFetch(depthtex0, full, 0).r;
	isThere = depth < 1.0;
	return toScene(toView((vec2(full) + 0.5) / vec2(size), depth, gbufferProjectionInverse));
}

void main() {
	ivec2 pixel = ivec2(gl_GlobalInvocationID.xy);
	size = textureSize(depthtex0, 0);
	ivec2 last = textureSize(FROM, 0) - 1;
	vec4 here = texelFetch(FROM, pixel, 0);
	bool isThere;
	vec3 scene = sceneAt(pixel, isThere);
	float ownNormal = texelFetch(colortex1, min(pixel * RAY_PIXEL, size - 1), 0).g;
#ifdef KEEPS
	imageStore(raysOld, pixel, here);
	imageStore(rayPlaces, pixel, uvec4(packPlace(isThere && here.a > 0.0 ? length(scene) : 60000.0, ownNormal)));
#endif
	if (here.a == 0.0 || !isThere) {
		imageStore(TO, pixel, here);
		return;
	}
	vec3 normal = unpackNormal(ownNormal);
	float away = length(scene);
#if REACH == 1
	// A single ray that has found something bright makes a pixel that nothing around it explains
	vec3 most = vec3(0.0);
	for (int i = 0; i < 4; i++) {
		ivec2 next = pixel + ivec2(i < 2 ? i * 2 - 1 : 0, i < 2 ? 0 : i * 2 - 5);
		most = max(most, texelFetch(FROM, clamp(next, ivec2(0), last), 0).rgb);
	}
	here.rgb = min(here.rgb, most);
#endif
	float bright = luminance(here.rgb);
	// The fewer pictures, the less the pixel itself can be trusted
	float loose = 0.25 + 4.0 / here.a;
	float spreads = mix(1.0, 0.4, saturate((here.a - 8.0) / 32.0));
	vec3 sum = here.rgb;
	float weights = 1.0;
	for (int y = -1; y <= 1; y++) {
		for (int x = -1; x <= 1; x++) {
			ivec2 next = pixel + ivec2(x, y) * REACH;
			if (x == 0 && y == 0 || any(lessThan(next, ivec2(0))) || any(greaterThan(next, last))) {
				continue;
			}
			vec4 light = texelFetch(FROM, next, 0);
			bool isOther;
			vec3 place = sceneAt(next, isOther);
			vec3 side = unpackNormal(texelFetch(colortex1, min(next * RAY_PIXEL, size - 1), 0).g);
			if (light.a == 0.0 || !isOther || dot(side, normal) < 0.7) {
				continue;
			}
			float beside = abs(dot(place - scene, normal)) / (0.02 + 0.004 * away * float(REACH));
			float there = luminance(light.rgb);
			float other = abs(there - bright) / (max(there, bright) * loose + 0.002);
			float weight = (x == 0 || y == 0 ? 0.6 : 0.36) * spreads * exp(-beside * beside - other) * min(light.a, 8.0) / min(here.a, 8.0);
			sum += light.rgb * weight;
			weights += weight;
		}
	}
	imageStore(TO, pixel, vec4(sum / weights, here.a));
}
