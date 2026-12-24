// Goes over the terrain of Distant Horizons that is in view, and hands on the blocks of 32 faces that could be seen
layout(local_size_x = 64) in;

#include "frame.glsl"
#include "depth.glsl"
#include "far.glsl"
#include "fartest.glsl"

layout(std430, binding = 1) readonly buffer Runs { uvec2 runs[]; }; // the first block and how many, one group of work at most
layout(std430, binding = 5) writeonly buffer Work { uvec2 work[]; };

uniform int Total; // runs
uniform int Region; // how many blocks fit into Work
uniform vec4 Planes[6];
const int PlaneCount = 6;
#include "planes.glsl"

void main() {
	uint index = gl_WorkGroupID.y * ROW + gl_WorkGroupID.x;
	uvec2 run = index < uint(Total) ? runs[index] : uvec2(0u);
	if (gl_LocalInvocationID.x >= run.y) {
		return;
	}
	uint block = run.x + gl_LocalInvocationID.x;
	uvec3 low = farPlace(blocks[block].words[0], blocks[block].words[1]);
	uvec3 high = uvec3(blocks[block].words[1] >> 16, blocks[block].words[2] & 0xFFFFu, blocks[block].words[2] >> 16);
	uint sides = blocks[block].words[3] >> 24;
	vec3 origin = farOrigin(block);
	float reach = PUSH + spare(origin + vec3(low), vec3(high - low));
	if (sides == 0u || !inView(origin + vec3(low) - reach, origin + vec3(high) + reach) || !canBeSeen(origin, low, high, sides)) {
		return;
	}
	uint entry = atomicAdd(entries, 1u);
	if (entry < uint(Region)) {
		uint groups = (entry + 2u) / 2u;
		atomicMax(groupsX, min(groups, ROW));
		if (groups > ROW) {
			atomicMax(groupsY, (groups + ROW - 1u) / ROW);
		}
		work[entry] = uvec2(block, 0xFFFFFFFFu);
	}
}
