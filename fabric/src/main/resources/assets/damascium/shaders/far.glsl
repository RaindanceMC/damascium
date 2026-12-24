// What FarQuads writes: the faces of Distant Horizons in entries of five words, and what is known about 32 of them together
struct FarEntry { uint words[5]; }; // x and y, z and the size along the first axis, the size along the second, light, material and side, two colors
struct FarBlock { uint words[4]; }; // the box around its faces, the section, and from bit 24 on one bit for each side in it
// Of a section. The first one is nobody's, see farBit
struct FarPlace { ivec3 corner; uint isListed; }; // 1 if it is, 3 if its faces have a texture instead of a second color

const uint FAR_UP = 1u;
const uint FAR_WHOLE = 6u; // no side, but the first of four entries that hold a corner each
const uint FAR_REST = 7u; // the other three, or a gap

const uint FAR_WATER = 12u; // as packs call it
const float FAR_ABOVE_WATER = 1.0 / 9.0; // Water does not fill its blocks. Distant Horizons brings its own height

uint farSide(uint third) {
	return third >> 29;
}

uvec3 farPlace(uint first, uint second) {
	return uvec3(first & 0xFFFFu, first >> 16, second & 0xFFFFu);
}

// In which section of the world the blocks behind a face are, if its lowest corner is there. Those that look up, south or east stand at the
// end of theirs
ivec3 farSection(ivec3 corner, uint side) {
	return corner - ivec3(side == 5u, side == FAR_UP, side == 3u) >> 4;
}

// The table of near sections is a box, with a bit for each of them: first upwards, then along x and z. Its size is in the first place,
// after how many others it begins, and there its lowest corner comes first. Gives -1 for what is not in it
int farBit(ivec3 section, FarPlace first, FarPlace corner) {
	uvec3 cell = uvec3(section - corner.corner);
	uvec2 size = uvec2(first.corner.yz); // along x and z, and upwards
	bool isInside = all(lessThan(cell, size.xyx));
	return isInside ? int((cell.z * size.x + cell.x) * size.y + cell.y) : -1;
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
