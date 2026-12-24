// What FarQuads writes: the faces of Distant Horizons in entries of five words, and what is known about 32 of them together
struct FarEntry { uint words[5]; }; // x and y, z and the size along the first axis, the size along the second, light, material and side, two colors
struct FarBlock { uint words[4]; }; // the box around its faces, the section, and from bit 24 on one bit for each side in it
struct FarPlace { ivec3 corner; uint isListed; }; // of a section

const uint FAR_WHOLE = 6u; // no side, but the first of four entries that hold a corner each
const uint FAR_REST = 7u; // the other three, or a gap

uint farSide(uint third) {
	return third >> 29;
}

uvec3 farPlace(uint first, uint second) {
	return uvec3(first & 0xFFFFu, first >> 16, second & 0xFFFFu);
}

// How far a face reaches along x, y and z
uvec3 farSize(uint side, uint along, uint across) {
	return side < 2u ? uvec3(along, 0u, across) : side < 4u ? uvec3(along, across, 0u) : uvec3(0u, across, along);
}
