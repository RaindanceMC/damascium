// Where a shader pack gets the corners of far terrain from, see core/far.vsh for how a face is written down
// PLANTS  the faces are sheets with holes
// CUT     near the blocks, each instance is another part of a face. See docs/proof/horizon.md, 10
// DAMASCIUM_FEEDBACK  the corners tell how far the pack moves them, see CornerFeedback
// FOREIGN  the faces are those of Distant Horizons: corners stand a bit beside their place, and the last number is the color of the upper
//         ones. The few that are no rectangles along the grid are four entries, one for each corner. See FarQuads
// SHARED  what the blocks draw as well is only left out where they are in front of the ring of docs/proof/horizon.md, 6
#include "edges.glsl"
// DistantInputs and PerPixel know some of this by its name
struct FarEntry { uint words[4]; };
struct FarPlace { ivec3 corner; uint about; }; // where the corner stands that the places are counted from, in the world. See farIsFiner
layout(std430, binding = 9) readonly buffer DamasciumFaces { uvec4 damascium_faces[]; }; // the first four numbers of each
layout(std430, binding = 10) readonly buffer DamasciumLooks { uint damascium_looks[]; }; // and the last one
layout(std430, binding = 11) readonly buffer DamasciumNear { uint damascium_near[]; }; // a bit for each section that is drawn from its blocks
layout(std430, binding = 12) readonly buffer DamasciumPlaces { FarPlace damascium_sections[]; }; // of the meshes, see FarTerrain
layout(std430, binding = 14) readonly buffer DamasciumOwners { uint damascium_owners[]; }; // the mesh for each 32 faces
uniform ivec4 damascium_NearStart; // the lowest of the near sections, and how many there are along x and z
uniform int damascium_NearHeight;
uniform ivec3 damascium_CameraBlock;
uniform vec3 damascium_CameraOffset;
uniform bool damascium_IsTextured;
uniform float damascium_Fine; // see damascium_growth
#ifdef SHARED
uniform vec4 damascium_Ring; // where its first and its last pixels are, how high the sea lies above the camera, and its turn. Or all 0
bool damascium_isShared;
#endif
#ifdef CUT
uniform float damascium_CutEnd; // how many blocks away along each axis
#endif
uniform float damascium_Seam; // by which angle faces reach over their edges

const uint FAR_UP = 1u;
const uint FAR_WHOLE = 6u; // no side
const uint FAR_REST = 7u; // of a whole one, or nothing
const uint FAR_WATER = 12u; // as packs call it
const float FAR_ABOVE_WATER = 1.0 / 9.0; // it does not fill its blocks
const float FAR_MOST_OVERLAP = 1.0 / 64.0;

// As in FarQuads, a byte for each corner. The lowest two bits say at which ends of both axes it is
const uint damascium_corners[6] = uint[6](0xCC4E47C5u, 0xC5474ECCu, 0x35171E3Cu, 0x3C1E1735u, 0xD25371F0u, 0xF07153D2u);

uvec4 iris_Place;
vec4 iris_Color;
uvec4 iris_Extra;
vec3 damascium_from;
uvec2 damascium_end; // at which ends of the face the corner is
vec2 damascium_onFace; // in blocks
uvec2 damascium_pattern; // for pattern.glsl
uint damascium_texture;
bool damascium_gone;

// What all corners of the face have in common
uint damascium_quad;
FarEntry damascium_face;
FarPlace damascium_section;
uint damascium_side;
uvec4 damascium_part; // which blocks of the face are drawn: the first one along both axes, and how many
bool damascium_isCut; // see DistantInputs.nearby

uvec3 farPlace(uint first, uint second) {
	return uvec3(first & 0xFFFFu, first >> 16, second & 0xFFFFu);
}

uvec3 farSize(uint side, uint along, uint across) {
	return side < 2u ? uvec3(along, 0u, across) : side < 4u ? uvec3(along, across, 0u) : uvec3(0u, across, along);
}

// A block behind a face whose lowest corner is there. Those that look up, south or east stand at the end of theirs
ivec3 farBehind(ivec3 corner, uint side) {
	return corner - ivec3(side == 5u, side == FAR_UP, side == 3u);
}

// In which section of the world that is
ivec3 farSection(ivec3 corner, uint side) {
	return farBehind(corner, side) >> 4;
}

// Whether finer tiles are drawn there, see FarTerrain.list. The corner is in blocks from that of the place
bool farIsFiner(FarPlace place, ivec3 corner, uint side) {
	uvec2 part = uvec2(farBehind(corner, side).xz >> int(place.about >> 8 & 31u));
	return (place.about >> 16 >> (part.y * 4u + part.x & 15u) & 1u) != 0u;
}

// Whether the blocks themselves are drawn. See docs/proof/horizon.md, 3
bool damascium_isNear(ivec3 corner, uint side) {
	uvec3 cell = uvec3(farSection(corner, side) - damascium_NearStart.xyz);
	uvec3 size = uvec3(damascium_NearStart.w, damascium_NearHeight, damascium_NearStart.w);
	if (any(greaterThanEqual(cell, size))) {
		return false;
	}
	uint bit = (cell.z * size.x + cell.x) * size.y + cell.y;
	return (damascium_near[4u + (bit >> 5)] >> (bit & 31u) & 1u) != 0u;
}

// Whether the blocks are all there is to see
bool damascium_isReplaced(ivec3 corner, uint side) {
	bool isNear = damascium_isNear(corner, side);
#ifdef SHARED
	damascium_isShared = isNear;
	return isNear && damascium_Ring.y == 0.0;
#else
	return isNear;
#endif
}

// Large faces and small ones beside them share an edge, but no corners. See docs/proof/horizon.md, 4
vec3 damascium_overlap(vec3 from, uint side, uint along, uint across) {
	vec3 plane = vec3(farSize(side, 1u, 1u));
	vec3 outwards = plane * (2.0 * vec3(farSize(side, along, across)) - 1.0);
	float away = length(from);
	float above = dot(from, 1.0 - plane);
	vec3 more = damascium_Seam * away * sqrt(from * from + above * above) / max(abs(above), 1e-3);
	return outwards * min(more, away * FAR_MOST_OVERLAP);
}

// Plants stop shrinking at a distance of so many blocks. Beyond that some of them grow, and the others are left out. See
// docs/proof/horizon.md, 5
float damascium_growth(float away) {
	return max(away / damascium_Fine - 1.0, 0.0);
}

bool damascium_stays(ivec3 corner, vec2 size, float growth) {
	uvec3 seed = uvec3(corner) * uvec3(0x8DA6B343u, 0xD8163841u, 0xCB1AB31Fu);
	uint number = seed.x ^ seed.y ^ seed.z;
	number = (number ^ number >> 15) * 0x2C1B3C6Du;
	number = (number ^ number >> 12) * 0x297A2D39u;
	number ^= number >> 15;
	return float(number >> 8) / 16777216.0 < size.x * size.y / ((size.x + growth) * (size.y + growth));
}

// PerPixel has another answer for this, and for damascium_isNear
uint damascium_listed() {
	return uint(gl_VertexID) >> 2;
}

#ifdef CUT
// As FarDraws.parts expects it: 4 times 4 parts, which end where a multiple of 4 blocks does. Packs always have OpenGL
void damascium_cut(uvec3 inTile, uint side, uvec2 size, vec3 first) {
	vec3 last = first + vec3(farSize(side, size.x, size.y));
	vec3 away = max(first, -last);
	uvec3 along = farSize(side, 1u, 0u) * (inTile & 15u);
	uvec3 across = farSize(side, 0u, 1u) * (inTile & 15u);
	uvec2 begin = uvec2(along.x + along.y + along.z, across.x + across.y + across.z);
	uvec2 end = begin + size;
	if (max(away.x, away.z) >= damascium_CutEnd || max(end.x, end.y) > 16u) {
		damascium_gone = damascium_gone || gl_InstanceID != 0;
		return;
	}
	uvec2 square = uvec2(gl_InstanceID & 3, gl_InstanceID >> 2) * 4u;
	uvec2 from = max(square, begin);
	uvec2 to = min(square + 4u, end);
	damascium_gone = damascium_gone || any(greaterThanEqual(from, to));
	damascium_part = uvec4(from - begin, to - from);
}
#endif

void damascium_readFace() {
	damascium_quad = damascium_listed();
	uvec4 words = damascium_faces[damascium_quad];
	damascium_face = FarEntry(uint[4](words.x, words.y, words.z, words.w));
	damascium_section = damascium_sections[damascium_owners[damascium_quad >> 5]];
	uint side = words.z >> 29;
	ivec3 place = ivec3(farPlace(words.x, words.y));
#ifdef FOREIGN
	damascium_gone = side == FAR_REST;
#else
	damascium_gone = side >= FAR_WHOLE || farIsFiner(damascium_section, place, side)
		|| damascium_isReplaced(damascium_section.corner + place, side);
#endif
	damascium_side = min(side, 5u);
	damascium_part = uvec4(0u, 0u, words.y >> 16, words.z & 0xFFFFu);
	damascium_isCut = false;
#ifdef CUT
	damascium_cut(uvec3(place), damascium_side, damascium_part.zw,
		vec3(damascium_section.corner + place - damascium_CameraBlock) - damascium_CameraOffset);
#endif
}

// PerPixel reads it only once
void damascium_findFace() {
	damascium_readFace();
}

#ifdef FOREIGN
void damascium_inputs() {
	damascium_findFace();
	uint corner = uint(gl_VertexID & 3);
	uint third = damascium_face.words[2];
	uvec3 place;
	if (third >> 29 == FAR_WHOLE) {
		uvec4 own = damascium_faces[damascium_quad + corner];
		uint look = damascium_looks[damascium_quad + corner];
		place = farPlace(own.x, own.y);
		iris_Place = uvec4(place, own.y >> 16);
		iris_Color = unpackUnorm4x8(own.w);
		iris_Extra = uvec4(look, look >> 8, look >> 16, look >> 24) & 0xFFu;
	} else {
		uint side = damascium_side;
		uint how = damascium_corners[side] >> (corner * 8u);
		uvec2 end = uvec2(how & 1u, how >> 1 & 1u);
		place = farPlace(damascium_face.words[0], damascium_face.words[1]) + farSize(side, end.x * damascium_part.z, end.y * damascium_part.w);
		damascium_end = end;
		iris_Place = uvec4(place, (third >> 16 & 0xFFu) | (how >> 2 & 0x3Fu) << 8);
		iris_Color = unpackUnorm4x8(side > 1u && end.y != 0u ? damascium_looks[damascium_quad] : damascium_face.words[3]);
		iris_Extra = uvec4(third >> 24 & 31u, side, 0u, 0u);
	}
	damascium_texture = 0u;
	damascium_onFace = vec2(0.0);
	damascium_pattern = uvec2(0u);
	precise vec3 position = vec3(damascium_section.corner - damascium_CameraBlock + ivec3(place))
		+ (vec3(iris_push(iris_Place.w >> 8), 0.0, iris_push(iris_Place.w >> 12)) - damascium_CameraOffset);
	damascium_from = position;
}
#else
void damascium_inputs() {
	damascium_findFace();
	uint side = damascium_side;
	uvec3 place = farPlace(damascium_face.words[0], damascium_face.words[1]);
	uint third = damascium_face.words[2];
	uint look = damascium_looks[damascium_quad]; // the texture, and what stands around the face
	ivec3 corner = damascium_section.corner + ivec3(place);
	uvec2 count = uvec2(damascium_face.words[1] >> 16, third & 0xFFFFu);
	uint how = damascium_corners[side] >> (8 * (gl_VertexID & 3));
	uvec2 end = uvec2(how & 1u, how >> 1 & 1u);
	uvec2 onFace = damascium_part.xy + end * damascium_part.zw;
	damascium_end = end;
	vec2 size = vec2(count);
	uint material = third >> 24 & 31u;
	iris_Place = uvec4(place, third >> 16 & 0xFFu);
	iris_Extra = uvec4(material, side, 0u, 0u);
	iris_Color = unpackUnorm4x8(damascium_face.words[3]);
	damascium_texture = look & 0xFFFFu;
	damascium_onFace = vec2(onFace);
	// Packs only know one color for all of it
	iris_Color.rgb *= 1.0 - farDarkness(look >> 16, 0.5 * size, size, size);
#ifndef PLANTS
	look = damascium_IsTextured ? look : look & 0xFF0000u;
#endif
	damascium_pattern = uvec2(count.x | count.y << 16, (look & 0xFFFFFFu) | side << 24);

	vec3 low = vec3(corner - damascium_CameraBlock) - damascium_CameraOffset;
#ifdef SHARED
	vec3 high = low + vec3(farSize(side, count.x, count.y));
	damascium_gone = damascium_gone || damascium_isShared && length(max(abs(low.xz), abs(high.xz))) < damascium_Ring.x;
#endif
	precise vec3 position = vec3(corner + ivec3(farSize(side, onFace.x, onFace.y)) - damascium_CameraBlock) - damascium_CameraOffset;
	if (material == FAR_WATER && side == FAR_UP) {
		position.y -= FAR_ABOVE_WATER;
	}
	if (damascium_Seam > 0.0 && !damascium_isCut) {
		position += damascium_overlap(position, side, end.x, end.y);
	}
	damascium_from = position;
#ifdef PLANTS
	// The sheet goes through the middle of the blocks and not along their side
	damascium_from -= vec3(side == 5u, 0.0, side == 3u) * 0.5;
	float growth = damascium_growth(length(low));
	damascium_gone = damascium_gone || !damascium_stays(corner, size, growth);
	damascium_from += growth * (vec3(farSize(side, 1u, 0u)) * (float(end.x) - 0.5) + vec3(0.0, float(end.y), 0.0));
#endif
}
#endif

vec4 iris_vertex() {
	return vec4(damascium_from, 1.0);
}

#ifdef DAMASCIUM_FEEDBACK
#include "feedback.glsl"
#endif
void damascium_outputs() {
	if (damascium_gone) {
		gl_Position = vec4(0.0, 0.0, 0.0, 1.0);
		return;
	}
#ifdef DAMASCIUM_FEEDBACK
	damascium_report(damascium_from, damascium_quad);
#endif
}
