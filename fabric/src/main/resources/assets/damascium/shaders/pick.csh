// Tests every quad on its own against the depth of what is drawn already, block by block. Lists those that could be seen:
// from the start of a layer the ones that are drawn already, from its end the new ones that still have to be. Together they
// are what the next frame starts with.
layout(local_size_x = 64) in;

#include "frame.glsl"
#include "depth.glsl"

#ifdef FAR
#include "far.glsl"
#include "fartest.glsl"
layout(std430, binding = 0) readonly buffer Entries { FarEntry quads[]; };
#else
layout(std430, binding = 0) readonly buffer Blocks { ivec4 blocks[]; };
layout(std430, binding = 5) readonly buffer Boxes { uvec2 boxes[]; };
#endif
layout(std430, binding = 1) readonly buffer Work { uvec2 work[]; };
layout(std430, binding = 2) buffer Visible { uint visible[]; }; // one bit per quad, all zero before this
layout(std430, binding = 3) writeonly buffer List { uint list[]; };
layout(std430, binding = 6) readonly buffer Drawn { uint drawn[]; }; // the same bits of the last frame

#ifndef VULKAN
uniform int Region;
uniform ivec4 ListStarts; // of the layers, and the end of the last
#ifndef FAR
uniform ivec3 CameraBlock;
uniform vec3 CameraOffset;
#endif
#endif

shared uint picked[2];
shared uint known[2];
shared uint knownStart[2];
shared uint freshStart[2];

#ifdef FAR
bool canBeSeen(uint quad, uint block, uint layer) {
	uint third = quads[quad].words[2];
	uint side = farSide(third);
	if (side == FAR_REST) {
		return false;
	}
	uint second = quads[quad].words[1];
	uvec3 low = farPlace(quads[quad].words[0], second);
	uvec3 high = low;
	if (side == FAR_WHOLE) {
		for (uint i = 1u; i < 4u; i++) {
			uvec3 corner = farPlace(quads[quad + i].words[0], quads[quad + i].words[1]);
			low = min(low, corner);
			high = max(high, corner);
		}
	} else {
		high += farSize(side, second >> 16, third & 0xFFFFu);
	}
	if (layer == SHEETS) {
		float growth = farGrowth(length(farOrigin(block) + vec3(low)), Fine);
		if (!farStays(places[blocks[block].words[3] & 0xFFFFFFu].corner + ivec3(low), vec2(second >> 16, third & 0xFFFFu), growth, 0.001)) {
			return false;
		}
	}
	return !farIsReplaced(block, low, side) && canBeSeen(farOrigin(block), low, high, max(vec3(high - low), 1.0), 1u << side, layer);
}
#else
bool canBeSeen(uint quad, uint block, uint layer) {
	uvec3 low = uvec3(boxes[quad].x, boxes[quad].x >> 10, boxes[quad].x >> 20) & 1023u;
	uvec3 high = uvec3(boxes[quad].y, boxes[quad].y >> 10, boxes[quad].y >> 20) & 1023u;
	if (low.x > high.x) {
		return false; // only fills a gap
	}
	vec3 origin = vec3(blocks[block].xyz - CameraBlock) - CameraOffset;
	vec3 from = origin + vec3(low) / 32.0 - 8.0;
	vec3 size = vec3(high - low) / 32.0;
#ifdef LOOSE
	float more = spare(from, size, Loose[layer]);
	from -= more;
	size += 2.0 * more;
#endif
	return look(from, size) == VISIBLE;
}
#endif

void main() {
	uint part = gl_LocalInvocationID.x >> 5;
	uint i = gl_LocalInvocationID.x & 31u;
	uint entry = (gl_WorkGroupID.y * ROW + gl_WorkGroupID.x) * 2u + part;
	bool valid = entry < min(entries, uint(Region));
	uvec2 item = valid ? work[entry] : uvec2(0u);
	uint block = item.x & 0x7FFFFFFu;
	uint layer = item.x >> 27;
	if (i == 0u) {
		picked[part] = 0u;
	}
	memoryBarrierShared();
	barrier();
	if (((item.y >> i) & 1u) != 0u && canBeSeen(block * 32u + i, block, layer)) {
		atomicOr(picked[part], 1u << i);
	}
	memoryBarrierShared();
	barrier();
	if (i == 0u && picked[part] != 0u) {
		uint now = picked[part];
		uint before = now & drawn[block];
		// Other layers may share the block
		atomicOr(visible[block], now);
		known[part] = before;
		if (before != 0u) {
			knownStart[part] = uint(ListStarts[layer]) + atomicAdd(totals[layer].count, uint(bitCount(before)));
		}
		if (now != before) {
			uint quads = uint(bitCount(now ^ before));
			freshStart[part] = uint(ListStarts[layer + 1u]) - quads - atomicAdd(totals[3u + layer].count, quads);
		}
	}
	memoryBarrierShared();
	barrier();
	uint now = picked[part];
	if (((now >> i) & 1u) != 0u) {
		uint earlier = (1u << i) - 1u;
		if (((known[part] >> i) & 1u) != 0u) {
			list[knownStart[part] + uint(bitCount(known[part] & earlier))] = block * 32u + i;
		} else {
			list[freshStart[part] + uint(bitCount(now & ~known[part] & earlier))] = block * 32u + i;
		}
	}
}
