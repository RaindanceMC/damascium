// Follows rays through the blocks of lib/voxels.glsl, whatever the screen shows. Empty space is crossed in steps of 16, 4 or 2 blocks.
// Places are counted from the first block of the volume on
//
// stopping  one bit per block that a ray may end at, 4 blocks along each side together in two numbers
// distant   likewise one bit for each such group with anything in it
// painted   color of a block, and in the highest byte which of its eight parts are filled
uniform usampler3D blocksAround;
uniform usampler3D stopping;
uniform usampler3D distant;
uniform usampler3D painted;

struct Hit {
	float way;
	ivec3 block;
	int side; // like the game counts them: down, up, north, south, west, east
	uint kind;
	uint paint;
	vec3 through; // what glass on the way has left over
};

const vec3 SIDES[6] = vec3[6](vec3(0.0, -1.0, 0.0), vec3(0.0, 1.0, 0.0), vec3(0.0, 0.0, -1.0), vec3(0.0, 0.0, 1.0), vec3(-1.0, 0.0, 0.0), vec3(1.0, 0.0, 0.0));

const int THROUGH_GLASS = 1; // it only colors the ray
const int THROUGH_WATER = 2;

#ifndef MOST_STEPS
#define MOST_STEPS 160
#endif

vec3 toVolume(vec3 scene) {
	return scene + cameraPositionFract + vec3(cameraPositionInt - volumeStart());
}

vec3 fromVolume(vec3 place) {
	return place - cameraPositionFract - vec3(cameraPositionInt - volumeStart());
}

ivec3 slotOf(ivec3 place) {
	return inVolume(place + volumeStart());
}

bool isBitSet(uvec2 bits, int at) {
	return ((at < 32 ? bits.x : bits.y) >> (at & 31) & 1u) != 0u;
}

int bitAt(ivec3 part) {
	return part.x + part.z * 4 + part.y * 16;
}

uvec2 bitsAt(usampler3D from, ivec3 at) {
	return uvec2(texelFetch(from, ivec3(at.x * 2, at.yz), 0).r, texelFetch(from, ivec3(at.x * 2 + 1, at.yz), 0).r);
}

int sideOf(int axis, vec3 direction) {
	return (axis == 0 ? 4 : axis == 1 ? 0 : 2) + int(direction[axis] < 0.0);
}

int smallest(vec3 v) {
	return v.x < v.y ? v.x < v.z ? 0 : 2 : v.y < v.z ? 1 : 2;
}

// Stairs and slabs. Way and axis are where the ray comes into the block, and afterwards where it meets something
bool meetsPart(uint parts, vec3 from, vec3 direction, vec3 inverse, inout float way, inout int axis) {
	ivec3 part = clamp(ivec3(floor((from + direction * way) * 2.0)), ivec3(0), ivec3(1));
	for (int i = 0; i < 4; i++) {
		if ((parts >> (part.x + part.y * 2 + part.z * 4) & 1u) != 0u) {
			return true;
		}
		vec3 ends = (vec3(part) * 0.5 + 0.5 * step(0.0, direction) - from) * inverse;
		axis = smallest(ends);
		way = ends[axis];
		part[axis] += direction[axis] > 0.0 ? 1 : -1;
		if (part[axis] < 0 || part[axis] > 1) {
			return false;
		}
	}
	return false;
}

// Whether the ray meets something, at most so far away. If not, the way is where it left the volume or ended
bool follow(vec3 from, vec3 direction, float most, int through, out Hit hit) {
	direction = mix(direction, vec3(1e-6), lessThan(abs(direction), vec3(1e-6)));
	vec3 inverse = 1.0 / direction;
	vec3 upper = step(0.0, direction);
	ivec3 at = ivec3(floor(from));
	ivec3 own = at;
	ivec3 shift = inVolume(volumeStart());
	ivec3 near = ivec3(-1);
	uvec2 nearBits = uvec2(0u);
	ivec3 group = ivec3(-1);
	uvec2 groupBits = uvec2(0u);
	float way = 0.0;
	int axis = 1;
	hit.through = vec3(1.0);
	hit.way = most;
	for (int i = 0; i < MOST_STEPS; i++) {
		if (way >= most) {
			return false;
		}
		if (any(lessThan(at, ivec3(0))) || any(greaterThanEqual(at, VOLUME))) {
			hit.way = way;
			return false;
		}
		ivec3 slot = at + shift;
		slot -= VOLUME * ivec3(greaterThanEqual(slot, VOLUME));
		int size = 1;
		if (slot >> 4 != near) {
			near = slot >> 4;
			nearBits = bitsAt(distant, near);
		}
		if ((nearBits.x | nearBits.y) == 0u) {
			size = 16;
		} else if (!isBitSet(nearBits, bitAt(slot >> 2 & 3))) {
			size = 4;
		} else {
			if (slot >> 2 != group) {
				group = slot >> 2;
				groupBits = bitsAt(stopping, group);
			}
			ivec3 part = slot & 3;
			if (!isBitSet(groupBits, bitAt(part))) {
				// Two blocks along each side are always in the same number
				uint half_ = part.y < 2 ? groupBits.x : groupBits.y;
				size = (half_ >> ((part.x & 2) + (part.z & 2) * 4) & 0x00330033u) == 0u ? 2 : 1;
			}
		}
		if (size == 1 && isBitSet(groupBits, bitAt(slot & 3))) {
			hit.paint = texelFetch(painted, slot, 0).r;
			hit.kind = texelFetch(blocksAround, slot, 0).r;
			uint parts = hit.paint >> 24;
			bool isWater = hit.kind == WATER_VOXEL;
			bool isGlass = hit.kind == CLEAR_VOXEL || hit.kind >= NAMED_VOXEL && hit.kind < NAMED_VOXEL * 100u && hit.kind % 100u == uint(GLASS);
			if (at == own && parts == 0xFFu) {
				// Things that are a bit smaller than their block, like chests
			} else if (isGlass && (through & THROUGH_GLASS) != 0) {
				hit.through *= hit.kind == CLEAR_VOXEL ? vec3(0.96) : hueOf(hit.kind / 100u);
			} else if (!isWater || (through & THROUGH_WATER) == 0) {
				float there = way;
				int side = axis;
				if (parts == 0xFFu || isWater || meetsPart(parts, from - vec3(at), direction, inverse, there, side)) {
					hit.way = there;
					hit.block = at;
					hit.side = sideOf(side, direction);
					return there < most;
				}
			}
		}
		// On to the next one of this size
		vec3 low = vec3(at & -size);
		vec3 ends = (low + upper * float(size) - from) * inverse;
		axis = smallest(ends);
		way = ends[axis];
		at = clamp(ivec3(floor(from + direction * way)), ivec3(low), ivec3(low) + size - 1);
		at[axis] = int(low[axis]) + (direction[axis] > 0.0 ? size : -1);
	}
	hit.way = way;
	return false;
}

// Where the light of a side is kept, see prepare3.csh
ivec3 faceAt(ivec3 slot, int side) {
	return slot + ivec3(VOLUME.x * (side & 1), 0, VOLUME.z * (side >> 1));
}

vec3 paintOf(uint paint) {
	return toLight(vec3(paint & 255u, paint >> 8 & 255u, paint >> 16 & 255u) / 255.0);
}

// Two numbers that fill a square evenly over the pictures, others in each pixel
vec2 spreadAt(vec2 pixel, int number) {
	return fract(vec2(ditherAt(pixel), ditherAt(pixel.yx + 71.7)) + float(number & 1023) * vec2(0.7548777, 0.5698403));
}

// Around a normal, more often where light counts more
vec3 aroundNormal(vec3 normal, vec2 spread) {
	float angle = spread.x * 2.0 * PI;
	float height = 1.0 - 2.0 * spread.y;
	vec3 ball = vec3(vec2(cos(angle), sin(angle)) * sqrt(max(1.0 - height * height, 0.0)), height);
	return normalize(normal * 1.001 + ball);
}

// What colored glass leaves of the sun
vec3 throughGlass(vec3 scene, vec3 normal, vec3 light) {
	Hit hit;
	follow(toVolume(scene + normal * 0.02), light, 160.0, THROUGH_GLASS | THROUGH_WATER, hit);
	return hit.through;
}
