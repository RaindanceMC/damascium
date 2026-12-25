#version 430 compatibility
// Finds the bricks whose light has to be worked out again. Where nothing changes nothing is done
#include "/lib/common.glsl"
#include "/lib/torch.glsl"
#include "/lib/voxels.glsl"
#include "/lib/waking.glsl"

layout(local_size_x = 8, local_size_y = 8, local_size_z = 8) in;
#if LIGHT_REACH <= 64
const ivec3 workGroups = ivec3(2, 2, 2);
#elif LIGHT_REACH == 96
const ivec3 workGroups = ivec3(3, 3, 3);
#elif LIGHT_REACH == 128
const ivec3 workGroups = ivec3(4, 4, 4);
#else
const ivec3 workGroups = ivec3(6, 4, 6);
#endif

layout(r8ui) uniform uimage3D wakes;
uniform int frameCounter;

void main() {
	ivec3 slot = ivec3(gl_GlobalInvocationID);
	if (any(greaterThanEqual(slot, BRICKS))) {
		return;
	}
	int index = brickIndex(slot);
	// Which of all bricks in the world is there now
	ivec3 first = volumeStart() / 8;
	ivec3 brick = first + ivec3(uvec3(slot - first + BRICKS * 3000000) % uvec3(BRICKS));
	int place = (brick.x & 1023) | (brick.y & 1023) << 10 | (brick.z & 1023) << 20;
	// Nobody has to empty the buffer before the first picture, so there may be anything in it
	uint awake = bricks[index].awake & (WOKEN | LISTED | EMPTY) | (bricks[index].place != place ? EMPTY : 0u);
	bricks[index].place = place;
#ifdef IS_DAMASCIUM
	if (imageLoad(wakes, slot).r != 0u) {
		imageStore(wakes, slot, uvec4(0u));
		awake |= WOKEN;
		bricks[index].rays = min(bricks[index].rays, 6u);
	}
#else
	awake |= (index * 7 + frameCounter) % 16 == 0 ? WOKEN : 0u;
#endif
	if (awake == 0u) {
		return;
	}
	uint number = atomicAdd(waiting, 1u);
	if (number < MOST_AWAKE) {
		list[number] = uint(index) | ((awake & EMPTY) != 0u ? NEW_BRICK : 0u);
		awake = awake & ~WOKEN | LISTED;
	}
	bricks[index].awake = awake;
}
