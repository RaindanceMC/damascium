// Light that comes from everywhere: sends rays from what the screen shows. Several programs share the work, so that no single one takes longer
// than a driver allows. The last one mixes what they have found with the pictures before
// PART  counts from 0, which is the last one
#include "/lib/common.glsl"
#include "/lib/space.glsl"
#include "/lib/sky.glsl"
#include "/lib/shadow.glsl"
#include "/lib/light.glsl"
#include "/lib/glow.glsl"
#include "/lib/rays.glsl"
#include "/lib/raypixels.glsl"

layout(local_size_x = 8, local_size_y = 8) in;
#if RAY_LIGHT == 1
const vec2 workGroupsRender = vec2(0.5, 0.5);
#else
const vec2 workGroupsRender = vec2(1.0, 1.0);
#endif

#if PART == 0
layout(rgba16f) uniform writeonly image2D raysNow;
#endif
#if RAY_LIGHT > 3
layout(rgba16f) uniform image2D raysMore; // the sum of the parts so far
#endif
uniform sampler2D oldRays;
uniform usampler2D oldPlaces;
uniform sampler2D colortex1;
uniform mat4 gbufferPreviousModelView;
uniform mat4 gbufferPreviousProjection;
uniform vec3 cameraPosition;
uniform vec3 previousCameraPosition;
uniform vec3 sunPosition;
uniform int frameCounter;
uniform bool hasSkylight;
uniform ivec2 eyeBrightnessSmooth;
#include "/lib/arriving.glsl"
#ifdef LAMPS
#include "/lib/lamps.glsl"
#endif

#if RAY_LIGHT == 3 || RAY_LIGHT == 5
const int RAYS_EACH = 2;
#else
const int RAYS_EACH = 1;
#endif
#if RAY_LIGHT > 3
const int PARTS = 8;
#else
const int PARTS = 1;
#endif
const int LARGE = 4500000; // pixels of a picture from which on each part only does every second tile
const float MOST_PICTURES = 48.0;

#if PART == 0
vec4 before(vec3 scene, vec3 normal) {
	vec3 moved = scene + (cameraPosition - previousCameraPosition);
	vec4 screen = gbufferPreviousProjection * (gbufferPreviousModelView * vec4(moved, 1.0));
	ivec2 size = textureSize(oldRays, 0);
	vec2 at = (screen.xy / screen.w * 0.5 + 0.5) * vec2(size) - 0.5;
	if (screen.w <= 0.0) {
		return vec4(0.0);
	}
	vec2 part = fract(at);
	float away = length(moved);
	vec4 sum = vec4(0.0);
	float weights = 0.0;
	for (int i = 0; i < 4; i++) {
		ivec2 next = ivec2(i & 1, i >> 1);
		ivec2 pixel = ivec2(floor(at)) + next;
		if (any(lessThan(pixel, ivec2(0))) || any(greaterThanEqual(pixel, size))) {
			continue;
		}
		uint place = texelFetch(oldPlaces, pixel, 0).r;
		float there = unpackHalf2x16(place).x;
		vec3 side = unpackNormal(float(place >> 16) / 65535.0);
		// As seen flat along a surface neighbours are far apart
		float slope = 1.0 / max(abs(dot(normal, moved / away)), 0.08);
		if (abs(there - away) > 0.02 * away * slope + 0.05 || dot(side, normal) < 0.8) {
			continue;
		}
		vec2 share = mix(1.0 - part, part, vec2(next));
		float weight = share.x * share.y + 0.001;
		sum += texelFetch(oldRays, pixel, 0) * weight;
		weights += weight;
	}
	return weights > 0.01 ? sum / weights : vec4(0.0);
}
#endif

void main() {
	ivec2 pixel = ivec2(gl_GlobalInvocationID.xy);
	ivec2 size = textureSize(depthtex0, 0);
	ivec2 full = min(pixel * RAY_PIXEL, size - 1);
	vec4 data = texelFetch(colortex1, full, 0);
	int material = int(unpack2(data.z).x * 255.0 + 0.5);
	vec3 view;
	int seen = seenAt((vec2(full) + 0.5) / vec2(size), depthtex0, material == HAND ? 8.0 : 1.0, view);
	vec3 scene = toScene(view);
	if (seen != NEAR || material >= UNLIT || insideVolume(scene) <= 0.0) {
#if PART == 0
		imageStore(raysNow, pixel, vec4(0.0));
#endif
		return;
	}
	vec3 normal = unpackNormal(data.y);
	vec3 sun = normalize(mat3(gbufferModelViewInverse) * sunPosition);
	vec3 from = toVolume(scene + normal * (0.01 + 0.002 * length(scene)));
	vec3 light = vec3(0.0);
	int rays = RAYS_EACH * PARTS;
	bool isMine = true;
#if RAY_LIGHT > 3
	if (size.x * size.y > LARGE) {
		rays /= 2;
		isMine = (gl_WorkGroupID.x + gl_WorkGroupID.y + PART & 1u) == 0u;
	}
#endif
	for (int i = 0; i < RAYS_EACH && isMine; i++) {
		int number = (frameCounter * PARTS + PART) * RAYS_EACH + i;
		vec3 one = arrivesAlong(from, aroundNormal(normal, spreadAt(vec2(pixel), number)), sun);
		light += min(one, vec3(12.0));
#ifdef LAMPS
		vec2 spread = spreadAt(vec2(pixel) + 17.0, number);
		light += lightOfLamps(from, normal, vec3(spread, fract(ditherAt(vec2(pixel) + 5.0) + 0.618034 * float(number & 1023))));
#endif
	}
#if PART > 0
#if PART < 7
	light += imageLoad(raysMore, pixel).rgb;
#endif
	imageStore(raysMore, pixel, vec4(light, 1.0));
#else
#if RAY_LIGHT > 3
	light += imageLoad(raysMore, pixel).rgb;
#endif
	light /= float(rays);
	vec4 old = before(scene, normal);
	float pictures = min(old.a, MOST_PICTURES);
	imageStore(raysNow, pixel, vec4(mix(light, old.rgb, pictures / (pictures + 1.0)), pictures + 1.0));
#endif
}
