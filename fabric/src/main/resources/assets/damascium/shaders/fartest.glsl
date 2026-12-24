// What far.csh asks about a block of faces and pick.csh about each of them. See docs/proof/far.md, 3
layout(std430, binding = 7) readonly buffer Blocks { FarBlock blocks[]; };
layout(std430, binding = 8) readonly buffer Places { FarPlace places[]; };

uniform ivec3 CameraBlock;
uniform vec3 CameraOffset;
uniform vec3 Eye; // from the camera
uniform vec3 Tilt; // how far a shader pack may turn faces, only the first number counts here. See docs/PROOF.md, lemma 41

const float PUSH = 1.0 / 64.0; // more than corners are moved to the side
const float EDGE_ON = 0.001;

// Of its section, from the camera
vec3 farOrigin(uint block) {
	return vec3(places[blocks[block].words[3] & 0xFFFFFFu].corner - CameraBlock) - CameraOffset;
}

// Whether the blocks themselves are drawn. See docs/proof/horizon.md, 3
bool farIsNear(uint block, uvec3 low, uint side) {
	FarPlace first = places[0];
	if (first.corner.y == 0) {
		return false;
	}
	ivec3 corner = places[blocks[block].words[3] & 0xFFFFFFu].corner + ivec3(low);
	int bit = farBit(farSection(corner, side), first, places[first.corner.x]);
	return bit >= 0 && farIsSet(places[first.corner.x + 1 + (bit >> 7)], uint(bit));
}

// Sides has a bit for each side that faces in the box are on
bool canBeSeen(vec3 origin, uvec3 low, uvec3 high, uint sides) {
	vec3 from = origin + vec3(low) - PUSH;
	vec3 size = vec3(high - low) + 2.0 * PUSH;
	float more = spare(from, size);
	from -= more;
	size += 2.0 * more;
	vec3 to = from + size;
	vec3 away = max(abs(from - Eye), abs(to - Eye));
	vec3 edge = EDGE_ON + Tilt.x * (away.yzx + away.zxy);
	bvec3 before = lessThan(Eye - edge, to); // the eye may see what looks down, north or west
	bvec3 behind = greaterThan(Eye + edge, from); // up, south or east
	uint facing = uint(before.y) | uint(behind.y) << 1 | uint(before.z) << 2 | uint(behind.z) << 3 | uint(before.x) << 4
		| uint(behind.x) << 5 | 1u << FAR_WHOLE;
	return (sides & facing) != 0u && look(from, size) == VISIBLE;
}
