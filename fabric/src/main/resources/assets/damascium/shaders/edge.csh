// Finds out in which directions sections nearby reach the place where terrain ends, and how far up and down. See docs/proof/horizon.md, 6
layout(local_size_x = 64) in;

#include "frame.glsl"
#include "section.glsl"
#include "slices.glsl"

layout(std430, binding = 0) readonly buffer Sections { Section sections[]; };
layout(std430, binding = 1) readonly buffer Order { uint order[]; };

uniform int Total;
uniform ivec3 CameraBlock;
uniform vec3 CameraOffset;
uniform float Begin; // how many blocks away the first pixels end
uniform float Sea; // how high above the camera its surface lies

const float SPARE = 2.0; // for what a shader pack moves, and for the eye, which is not quite where the camera is

void main() {
	int index = int(gl_GlobalInvocationID.x);
	if (index >= Total) {
		return;
	}
	uint slot = order[index];
	vec3 origin = vec3(ivec3(sections[slot].x, sections[slot].y, sections[slot].z) - CameraBlock) - CameraOffset;
	vec3 low = unpackBound(origin, sections[slot].low) - SPARE;
	vec3 high = unpackBound(origin, sections[slot].high) + SPARE;
	float farthest = length(max(abs(low.xz), abs(high.xz)));
	if (farthest < Begin) {
		return;
	}
	vec2 beside = max(max(low.xz, -high.xz), 0.0);
	float nearest = max(length(beside), Begin);
	float down = low.y / (low.y < 0.0 ? nearest : farthest);
	float up = high.y / (high.y > 0.0 ? nearest : farthest);
	if (Sea < 0.0) {
		// Whoever looks further down sees water before anything ends
		down = max(down, (Sea - SPARE) / Begin);
	}
	if (up < down) {
		return;
	}

	vec2 middle = 0.5 * (low.xz + high.xz);
	float wide = 0.0;
	for (int corner = 0; corner < 4; corner++) {
		vec2 at = vec2((corner & 1) == 0 ? low.x : high.x, (corner & 2) == 0 ? low.z : high.z);
		wide = max(wide, abs(atan(middle.x * at.y - middle.y * at.x, dot(middle, at))));
	}
	float turn = atan(middle.y, middle.x);
	bool isAround = beside == vec2(0.0);
	int first = isAround ? 0 : int(floor((turn - wide) * PER_TURN));
	int last = isAround ? SLICES - 1 : int(floor((turn + wide) * PER_TURN));
	for (int i = first; i <= last; i++) {
		atomicMin(lowest[i & (SLICES - 1)], int(floor(down * STEPS)));
		atomicMax(highest[i & (SLICES - 1)], int(ceil(up * STEPS)));
	}
}
