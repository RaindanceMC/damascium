// What FarQuads writes: the faces of Distant Horizons in entries of five words, and what is known about 32 of them together
struct FarEntry { uint words[5]; }; // x and y, z and the size along the first axis, the size along the second, light, material and side, two colors
struct FarBlock { uint words[4]; }; // the box around its faces, the section, and from bit 24 on one bit for each side in it
// Of a section. The first one is nobody's and says where the bits of near chunks begin, and how many there are along each axis
struct FarPlace { ivec3 corner; uint isListed; }; // 1 if it is, 3 if its faces have a texture instead of a second color

const uint FAR_WHOLE = 6u; // no side, but the first of four entries that hold a corner each
const uint FAR_REST = 7u; // the other three, or a gap

uint farSide(uint third) {
	return third >> 29;
}

uvec3 farPlace(uint first, uint second) {
	return uvec3(first & 0xFFFFu, first >> 16, second & 0xFFFFu);
}

// In which chunk the blocks behind a face are, if its lowest corner is there. Those that look south or east stand at the end of theirs
ivec2 farChunk(ivec3 corner, uint side) {
	return corner.xz - ivec2(side == 5u, side == 3u) >> 4;
}

// Which bit says whether a chunk is near
uint farBit(ivec2 chunk, int side) {
	uvec2 cell = uvec2(chunk & side - 1);
	return cell.y * uint(side) + cell.x;
}

// Of 128 that are stored like a place
bool farIsSet(FarPlace bits, uint bit) {
	uint word = bit >> 5 & 3u;
	uint found = word == 3u ? bits.isListed : uint(bits.corner[word]);
	return (found >> (bit & 31u) & 1u) != 0u;
}

// How far a face reaches along x, y and z
uvec3 farSize(uint side, uint along, uint across) {
	return side < 2u ? uvec3(along, 0u, across) : side < 4u ? uvec3(along, across, 0u) : uvec3(0u, across, along);
}
