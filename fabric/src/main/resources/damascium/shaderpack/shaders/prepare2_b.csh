#version 430 compatibility
// Light moves from block to block. Each group works on a brick and also sees the blocks around it, so light gets some blocks further in each
// picture. As soon as nothing changes any more the brick falls asleep
#include "/lib/common.glsl"
#include "/lib/materials.glsl"
#include "/lib/torch.glsl"
#include "/lib/voxels.glsl"
#include "/lib/waking.glsl"

layout(local_size_x = 8, local_size_y = 8, local_size_z = 8) in;

layout(r11f_g11f_b10f) uniform image3D glow;
#ifdef RAYS
layout(r11f_g11f_b10f) uniform writeonly image3D faces;
layout(r32ui) uniform writeonly uimage3D stops;
layout(r32ui) uniform uimage3D distantStops;
uniform usampler3D painted;
shared uint bits[16]; // see rays.glsl
#ifdef LAMPS
layout(rgba32ui) uniform writeonly uimage3D lamps;
shared uint lampsHere[8]; // see lamps.glsl
#endif
#endif
uniform usampler3D blocksAround;

const int STEPS = 5;
const float LEFT = 0.80; // of the light, one block further
const float LEAST = 0.0025;

// A block and its light are 1 further in here than in the brick
shared vec3 lit[10 * 10 * 10];
shared uint sides; // to which light has changed, and whether it still changes inside

int cell(ivec3 at) {
	return (at.z * 10 + at.y) * 10 + at.x;
}

void readBlock(uint kind, out vec3 own, out vec3 passes) {
	own = vec3(0.0);
	passes = vec3(1.0);
	if (kind == AIR_VOXEL) {
		return;
	}
	if ((kind & LIGHT_VOXEL) != 0u) {
		own = pow(vec3(uvec3(kind >> 10, kind >> 5, kind) & 31u) / 31.0, vec3(2.0));
		passes = vec3(0.0);
	} else if (kind < NAMED_VOXEL) {
		passes = vec3(kind == WALL_VOXEL ? 0.0 : kind == PART_VOXEL || kind == LEAVES_VOXEL ? 0.7 : 1.0);
	} else {
		uint name = kind & NAME_BITS;
		vec3 hue = hueOf(name / 100u);
		if (int(name % 100u) == GLASS) {
			passes = hue;
		} else {
			own = hue * square(float((kind >> 12) + 1u) / 8.0);
			int material = int(name % 100u);
			passes = vec3(material == GLOWING || material == LAVA ? 0.0 : 1.0);
		}
	}
}

void main() {
	uint entry = list[gl_WorkGroupID.x];
	int index = int(entry & ~NEW_BRICK);
	bool isNew = (entry & NEW_BRICK) != 0u;
	ivec3 slot = ivec3(index % BRICKS.x, index / BRICKS.x % BRICKS.y, index / BRICKS.x / BRICKS.y);
	ivec3 first = slot * 8;
	// Beyond the edge of the volume there is nothing. The place after it holds what is on the other side
	ivec3 start = volumeStart() / 8;
	ivec3 inside = ivec3(uvec3(slot - start + BRICKS * 3000000) % uvec3(BRICKS));
	bvec3 isFirst = equal(inside, ivec3(0));
	bvec3 isLast = equal(inside, BRICKS - 1);

	for (int i = int(gl_LocalInvocationIndex); i < 1000; i += 512) {
		ivec3 at = ivec3(i % 10, i / 10 % 10, i / 100);
		bool isOutside = any(equal(at, ivec3(0))) || any(equal(at, ivec3(9)));
		bool isBeyond = any(bvec3(uvec3(equal(at, ivec3(0))) & uvec3(isFirst))) || any(bvec3(uvec3(equal(at, ivec3(9))) & uvec3(isLast)));
		lit[i] = isBeyond || (isNew && !isOutside) ? vec3(0.0)
			: min(imageLoad(glow, (first + at - 1 + VOLUME) % VOLUME).rgb, vec3(1.0));
	}
	sides = 0u;
#ifdef RAYS
	bits[gl_LocalInvocationIndex & 15u] = 0u;
#ifdef LAMPS
	lampsHere[gl_LocalInvocationIndex & 7u] = 0u;
#endif
#endif

	ivec3 here = ivec3(gl_LocalInvocationID);
	int middle = cell(here + 1);
	vec3 own;
	vec3 passes;
	uint kind = texelFetch(blocksAround, first + here, 0).r;
	readBlock(kind, own, passes);
	memoryBarrierShared();
	barrier();
#ifdef RAYS
	if (texelFetch(painted, first + here, 0).r >> 24 != 0u || kind == WATER_VOXEL) {
		ivec3 part = here & 3;
		ivec3 group = here >> 2;
		int at = part.x + part.z * 4 + part.y * 16;
		atomicOr(bits[(group.x + group.y * 2 + group.z * 4) * 2 + (at >> 5)], 1u << (at & 31));
	}
#ifdef LAMPS
	if (own != vec3(0.0)) {
		atomicMax(lampsHere[(here.x + here.z * 3 + here.y * 5) & 7], 0x8000u | uint(here.x | here.y << 3 | here.z << 6));
	}
#endif
	if (isNew) {
		for (int side = 0; side < 6; side++) {
			imageStore(faces, first + here + ivec3(VOLUME.x * (side & 1), 0, VOLUME.z * (side >> 1)), vec4(0.0));
		}
	}
#endif
	vec3 before = lit[middle];
	vec3 now = before;
	vec3 last = before;
	for (int i = 0; i < STEPS; i++) {
		vec3 a = max(lit[middle - 1], lit[middle + 1]);
		vec3 b = max(lit[middle - 10], lit[middle + 10]);
		vec3 c = max(lit[middle - 100], lit[middle + 100]);
		last = now;
		now = max(own, passes * LEFT * max(a, max(b, c)));
		now *= step(LEAST, max(now.r, max(now.g, now.b)));
		lit[middle] = now;
		memoryBarrierShared();
		barrier();
	}
	imageStore(glow, first + here, vec4(now, 1.0));

	// Numbers in the image are a bit rounded, that must not count as a change
	vec3 moved = abs(now - before) - 0.04 * max(now, before);
	if (max(moved.r, max(moved.g, moved.b)) > 0.0) {
		uint toSides = uint(here.x == 0) | uint(here.x == 7) << 1 | uint(here.y == 0) << 2 | uint(here.y == 7) << 3 | uint(here.z == 0) << 4
			| uint(here.z == 7) << 5;
		vec3 still = abs(now - last) - 0.04 * max(now, last);
		toSides |= uint(max(still.r, max(still.g, still.b)) > 0.0) << 6;
		atomicOr(sides, toSides);
	}
	memoryBarrierShared();
	barrier();
	if (gl_LocalInvocationIndex < 6u) {
		int side = int(gl_LocalInvocationIndex);
		int axis = side / 2;
		bool isUpper = side % 2 == 1;
		bool isEnd = isUpper ? isLast[axis] : isFirst[axis];
		if ((sides >> side & 1u) != 0u && !isEnd) {
			ivec3 next = slot;
			next[axis] = (next[axis] + (isUpper ? 1 : BRICKS[axis] - 1)) % BRICKS[axis];
			atomicOr(bricks[brickIndex(next)].awake, WOKEN);
		}
	} else if (gl_LocalInvocationIndex == 6u && (sides >> 6 & 1u) != 0u) {
		atomicOr(bricks[index].awake, WOKEN);
	} else if (gl_LocalInvocationIndex == 7u) {
		atomicAnd(bricks[index].awake, ~(LISTED | EMPTY));
		if (isNew) {
			bricks[index].rays = 0u;
		}
	}
#ifdef RAYS
	if (gl_LocalInvocationIndex < 16u) {
		int i = int(gl_LocalInvocationIndex);
		ivec3 group = ivec3(i >> 1 & 1, i >> 2 & 1, i >> 3);
		ivec3 at = first / 4 + group;
		imageStore(stops, ivec3(at.x * 2 + (i & 1), at.yz), uvec4(bits[i]));
#ifdef LAMPS
	} else if (gl_LocalInvocationIndex == 17u) {
		imageStore(lamps, slot, uvec4(lampsHere[0] | lampsHere[1] << 16, lampsHere[2] | lampsHere[3] << 16, lampsHere[4] | lampsHere[5] << 16,
			lampsHere[6] | lampsHere[7] << 16));
#endif
	} else if (gl_LocalInvocationIndex == 16u) {
		// This brick has 8 bits in there, always all in the same number
		uint own_ = 0u;
		uint all = 0u;
		ivec3 at = first / 4;
		int word = (at.y & 3) >> 1;
		for (int i = 0; i < 8; i++) {
			ivec3 part = (at & 3) + ivec3(i & 1, i >> 1 & 1, i >> 2);
			uint bit = 1u << (part.x + part.z * 4 + part.y * 16 & 31);
			all |= bit;
			own_ |= (bits[i * 2] | bits[i * 2 + 1]) != 0u ? bit : 0u;
		}
		ivec3 place = ivec3((at.x >> 2) * 2 + word, at.yz >> 2);
		imageAtomicAnd(distantStops, place, ~all);
		imageAtomicOr(distantStops, place, own_);
	}
#endif
}
