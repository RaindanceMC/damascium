// Answers whether anything inside of a box could be seen, from the depth of what is drawn already. The margins are derived in
// docs/PROOF.md, lemma 1. A change of the arithmetic here or in terrain.vsh needs a new look at them.
// Vulkan has no single uniforms. There all of them come from given.glsl, together with farthestAt
#ifndef VULKAN
uniform mat4 ViewProjection;
uniform vec4 Magnitude; // how large the terms of a clip coordinate can get, per coordinate of the point
uniform vec2 DepthOf; // depth = x + y / w
uniform vec2 ScreenSize;
uniform float Snap; // corners are rounded to this fraction of a pixel
uniform sampler2D Pyramid;
uniform int Levels;
const float NEAREST = 0.0; // a depth right in front of the camera

float farthestAt(ivec2 at, int level) {
	return texelFetch(Pyramid, at, level).r;
}
#endif

const int OUTSIDE = 0; // or so small that it hits no pixel
const int HIDDEN = 1;
const int VISIBLE = 2;
const float K = 1.0 / 262144.0; // 64 half steps of a float
const float SLACK = 24.0 / 16777216.0;

float least4(vec4 four) {
	return min(min(four.x, four.y), min(four.z, four.w));
}

float most4(vec4 four) {
	return max(max(four.x, four.y), max(four.z, four.w));
}

#ifdef LOOSE
#ifndef VULKAN
uniform vec4 Loose; // how many blocks a shader pack may move a corner, by layer
uniform vec2 LoosePerBlock; // and how many more for each block of distance, if the shift of the picture is known and if it is not
uniform bool IsProbed; // whether somebody has tried to find that out
layout(std140, binding = 1) uniform Probe { ivec4 found; };
#endif
#include "shift.glsl"

// How much a box has to grow to still hold everything in it, if its corners move by that many blocks. See docs/PROOF.md, lemma 8
float spare(vec3 low, vec3 size, float blocks, bool isShiftKnown) {
	float perBlock = isShiftKnown ? LoosePerBlock.x : LoosePerBlock.y;
	vec3 along = vec3(ViewProjection[0].w, ViewProjection[1].w, ViewProjection[2].w);
	float farthest = dot(along, low) + ViewProjection[3].w + dot(max(along, vec3(0.0)), size);
	return blocks + perBlock * 1.02 * (max(farthest, 0.0) + 2.0 * blocks);
}

// For what is compared with the picture as it is
float spare(vec3 low, vec3 size, float blocks) {
	return spare(low, size, blocks, IsProbed && damascium_isShift(found));
}
#endif

int look(vec3 low, vec3 size) {
	vec3 first = (ViewProjection * vec4(low, 1.0)).xyw;
	vec3 x = ViewProjection[0].xyw * size.x;
	vec3 y = ViewProjection[1].xyw * size.y;
	vec3 z = ViewProjection[2].xyw * size.z;
	// Most faces lie in the grid, so their box is flat and has only four corners
	bool thick = false;
	if (size.x == 0.0) {
		x = z;
	} else if (size.y == 0.0) {
		y = z;
	} else {
		thick = size.z != 0.0;
	}
	const vec4 ALONG_X = vec4(0.0, 1.0, 0.0, 1.0);
	const vec4 ALONG_Y = vec4(0.0, 0.0, 1.0, 1.0);
	vec4 cornerX = first.x + x.x * ALONG_X + y.x * ALONG_Y;
	vec4 cornerY = first.y + x.y * ALONG_X + y.y * ALONG_Y;
	vec4 cornerW = first.z + x.z * ALONG_X + y.z * ALONG_Y;
	float nearest = least4(cornerW);
	vec4 behindW = cornerW + z.z;
	if (thick) {
		nearest = min(nearest, least4(behindW));
	}
	if (nearest < 0.1) {
		return VISIBLE; // too close to tell
	}
	vec4 pointX = cornerX / cornerW;
	vec4 pointY = cornerY / cornerW;
	vec2 least = vec2(least4(pointX), least4(pointY));
	vec2 most = vec2(most4(pointX), most4(pointY));
	if (thick) {
		pointX = (cornerX + z.x) / behindW;
		pointY = (cornerY + z.y) / behindW;
		least = min(least, vec2(least4(pointX), least4(pointY)));
		most = max(most, vec2(most4(pointX), most4(pointY)));
	}
	float error = K * (dot(Magnitude.xyz, max(abs(low), abs(low + size)) + 32.0) + Magnitude.w) / nearest;
	if (error > 0.01 || DepthOf.y >= 0.0) {
		return VISIBLE;
	}
#ifdef LOOSE
	if (IsProbed) {
		vec2 shift = damascium_shift(found);
		least += shift;
		most += shift;
	}
#endif
	vec2 margin = 1.25 * error * ScreenSize + Snap;
	least = (least * 0.5 + 0.5) * ScreenSize - margin;
	most = (most * 0.5 + 0.5) * ScreenSize + margin;
	if (any(greaterThan(ceil(least - 0.5), floor(most - 0.5))) || any(lessThan(most, vec2(0.0))) || any(greaterThan(least, ScreenSize))) {
		return OUTSIDE;
	}
	// One pyramid texel of level 0 covers 8x8 pixels
	vec2 limit = ScreenSize - 1.0;
	ivec2 from = ivec2(clamp(least, vec2(0.0), limit)) >> 3;
	ivec2 to = ivec2(clamp(most, vec2(0.0), limit)) >> 3;
	int level = min(findMSB(max(max(to.x - from.x, to.y - from.y), 1)), Levels - 1);
	from >>= level;
	to >>= level;
	if (any(greaterThan(to - from, ivec2(3)))) {
		return VISIBLE; // fills most of the screen, not worth the look
	}
	float farthest = NEAREST;
	for (int row = from.y; row <= to.y; row++) {
		for (int column = from.x; column <= to.x; column++) {
			farthest = max(farthest, farthestAt(ivec2(column, row), level));
		}
	}
	float depth = DepthOf.x + DepthOf.y / (nearest * (1.0 - error));
#ifndef VULKAN
	depth = depth * 0.5 + 0.5;
#endif
	return depth > farthest + SLACK ? HIDDEN : VISIBLE;
}
