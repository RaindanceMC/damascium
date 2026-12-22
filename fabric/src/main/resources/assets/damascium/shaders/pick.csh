// Tests every quad on its own against the depth of what is drawn already, block by block. Lists those that could be seen:
// from the start of a layer the ones that are drawn already, from its end the new ones that still have to be. Together they
// are what the next frame starts with.
layout(local_size_x = 128) in;

#include "frame.glsl"
#include "depth.glsl"

layout(std430, binding = 0) readonly buffer Blocks { ivec4 blocks[]; };
layout(std430, binding = 1) readonly buffer Work { uvec2 work[]; };
layout(std430, binding = 2) buffer Visible { uint visible[]; }; // one bit per quad, all zero before this
layout(std430, binding = 3) writeonly buffer List { uint list[]; };
layout(std430, binding = 5) readonly buffer Boxes { uvec2 boxes[]; };
layout(std430, binding = 6) readonly buffer Drawn { uint drawn[]; }; // the same bits of the last frame

#ifndef VULKAN
uniform int Region;
uniform ivec4 ListStarts; // of the layers, and the end of the last
uniform int Chunks;
uniform ivec3 CameraBlock;
uniform vec3 CameraOffset;
#endif

const uint CHUNK = 65536u; // quads per draw, as in Gpu

shared uint picked[4];
shared uint known[4];
shared uint knownStart[4];
shared uint freshStart[4];

bool canBeSeen(uint quad, uint block) {
	uvec3 low = uvec3(boxes[quad].x, boxes[quad].x >> 10, boxes[quad].x >> 20) & 1023u;
	uvec3 high = uvec3(boxes[quad].y, boxes[quad].y >> 10, boxes[quad].y >> 20) & 1023u;
	if (low.x > high.x) {
		return false; // only fills a gap
	}
	vec3 origin = vec3(blocks[block].xyz - CameraBlock) - CameraOffset;
	vec3 from = origin + vec3(low) / 32.0 - 8.0;
	vec3 size = vec3(high - low) / 32.0;
#ifdef LOOSE
	float more = spare(from, size);
	from -= more;
	size += 2.0 * more;
#endif
	return look(from, size) == VISIBLE;
}

uint reserveKnown(uint layer, uint quads) {
	uint start = atomicAdd(totals[layer], quads);
	uint chunk = start / CHUNK;
	uint fits = min(quads, (chunk + 1u) * CHUNK - start);
	uint draw = 2u * layer * uint(Chunks) + chunk;
	atomicAdd(draws[draw].count, fits * 6u);
	if (fits < quads) {
		atomicAdd(draws[draw + 1u].count, (quads - fits) * 6u);
	}
	return uint(ListStarts[layer]) + start;
}

// Fills the layer from its end. Chunks are drawn from the last to the first, each from its first filled place, so the list
// is still drawn in ascending order
uint reserveFresh(uint layer, uint quads) {
	uint start = atomicAdd(totals[3u + layer], quads);
	uint chunk = start / CHUNK;
	uint fits = min(quads, (chunk + 1u) * CHUNK - start);
	uint draw = (2u * layer + 2u) * uint(Chunks) - 1u - chunk;
	atomicAdd(draws[draw].count, fits * 6u);
	atomicAdd(draws[draw].first, 0u - fits * 6u);
	if (fits < quads) {
		atomicAdd(draws[draw - 1u].count, (quads - fits) * 6u);
		atomicAdd(draws[draw - 1u].first, 0u - (quads - fits) * 6u);
	}
	return uint(ListStarts[layer + 1u]) - start - quads;
}

void main() {
	uint part = gl_LocalInvocationID.x >> 5;
	uint i = gl_LocalInvocationID.x & 31u;
	uint entry = (gl_WorkGroupID.y * ROW + gl_WorkGroupID.x) * 4u + part;
	bool valid = entry < min(entries, uint(Region));
	uvec2 item = valid ? work[entry] : uvec2(0u);
	uint block = item.x & 0x7FFFFFFu;
	uint layer = item.x >> 27;
	if (i == 0u) {
		picked[part] = 0u;
	}
	memoryBarrierShared();
	barrier();
	if (((item.y >> i) & 1u) != 0u && canBeSeen(block * 32u + i, block)) {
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
			knownStart[part] = reserveKnown(layer, uint(bitCount(before)));
		}
		if (now != before) {
			freshStart[part] = reserveFresh(layer, uint(bitCount(now ^ before)));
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
