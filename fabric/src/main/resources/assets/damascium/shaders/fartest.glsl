// What far.csh asks about a block of faces and pick.csh about each of them. See docs/proof/far.md, 3
layout(std430, binding = 7) readonly buffer Blocks { FarBlock blocks[]; };
layout(std430, binding = 8) readonly buffer Places { FarPlace places[]; };

uniform ivec3 CameraBlock;
uniform vec3 CameraOffset;
uniform vec3 Eye; // from the camera
uniform vec3 Tilt; // how far a shader pack may turn faces, only the first number counts here. See docs/PROOF.md, lemma 41

uniform float Grazing; // how far the eye may be behind a face that is drawn all the same. See CameraPrecision.grazing
uniform float Fine; // see farGrowth
uniform float Seam; // as damascium_Seam

const float PUSH = 1.0 / 64.0; // more than corners are moved to the side
const float EDGE_ON = 0.001;
const uint SHEETS = 1u; // The layer of plants. They stand half a block before the side they are named after, and are seen from both sides

// Of its section, from the camera
vec3 farOrigin(uint block) {
	return vec3(places[blocks[block].words[3] & 0xFFFFFFu].corner - CameraBlock) - CameraOffset;
}

// By how many blocks a sheet in this box may have grown
float farMostGrowth(vec3 from, vec3 size) {
	return farGrowth(length(max(abs(from), abs(from + size))), Fine);
}

// How far along each axis faces in this box may reach over their edges. Sides has a bit for each side that they are on. See
// docs/proof/horizon.md, 4
vec3 farReach(vec3 from, vec3 size, uint sides) {
	vec3 to = from + size;
	vec3 most = max(abs(from), abs(to));
	float away = length(most);
	// The least distance of their planes from the eye
	vec3 above = max(max(from, -to), 1e-3);
	vec3 steep = vec3(notEqual(uvec3(sides) & uvec3(0x30u, 0x03u, 0x0Cu), uvec3(0u))) / above;
	vec3 steepest = max(steep.yzx, steep.zxy);
	vec3 reach = 1.01 * Seam * away * sqrt(1.0 + most * most * steepest * steepest);
	return min(reach, away * FAR_MOST_OVERLAP) * vec3(greaterThan(steepest, vec3(0.0)));
}

// Whether the blocks themselves are drawn, or finer tiles. See docs/proof/horizon.md, 3
bool farIsReplaced(uint block, uvec3 low, uint side) {
	FarPlace place = places[blocks[block].words[3] & 0xFFFFFFu];
	if (farIsFiner(place, ivec3(low), side)) {
		return true;
	}
	FarPlace first = places[0];
	if (first.corner.y == 0) {
		return false;
	}
	int bit = farBit(farSection(place.corner + ivec3(low), side), first, places[first.corner.x]);
	return bit >= 0 && farIsSet(places[first.corner.x + 1 + (bit >> 7)], uint(bit));
}

// Least is the size that the faces in this box have at least
bool canBeSeen(vec3 origin, uvec3 low, uvec3 high, vec3 least, uint sides, uint layer) {
	vec3 from = origin + vec3(low) - PUSH;
	vec3 size = vec3(high - low) + 2.0 * PUSH;
	vec3 reach = farReach(from, size, sides);
	if (layer == SHEETS) {
		float growth = farMostGrowth(from, size);
		from.xz -= 0.5 + 0.5 * growth;
		size += vec3(0.5, 0.0, 0.5) + growth;
	}
	float more = spare(from - reach, size + 2.0 * reach, Loose[layer]);
	from -= more;
	size += 2.0 * more;
	vec3 to = from + size;
	vec3 away = max(abs(from - Eye), abs(to - Eye));
	vec3 thin = 1.0 / least;
	vec3 edge = EDGE_ON + Tilt.x * (away.yzx + away.zxy) + Grazing * dot(away, away) * (thin.yzx + thin.zxy);
	bvec3 before = lessThan(Eye - edge, to); // the eye may see what looks down, north or west
	bvec3 behind = greaterThan(Eye + edge, from); // up, south or east
	uint facing = uint(before.y) | uint(behind.y) << 1 | uint(before.z) << 2 | uint(behind.z) << 3 | uint(before.x) << 4
		| uint(behind.x) << 5 | 1u << FAR_WHOLE;
	return (layer == SHEETS || (sides & facing) != 0u) && look(from - reach, size + 2.0 * reach) == VISIBLE;
}
