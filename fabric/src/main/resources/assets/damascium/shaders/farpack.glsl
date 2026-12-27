// Where a shader pack gets the corners of the terrain of Distant Horizons from. See docs/proof/far.md
#include "far.glsl"
#include "edges.glsl"
// PLANTS  the faces are sheets with holes
// CUT     near the blocks, each instance is another part of a face. See docs/proof/horizon.md, 10
// SHARED  what the blocks draw as well is only left out where they are in front of the ring of docs/proof/horizon.md, 6
layout(std430, binding = 9) readonly buffer DamasciumEntries { FarEntry damascium_entries[]; };
layout(std430, binding = 10) readonly buffer DamasciumBlocks { FarBlock damascium_blocks[]; };
layout(std430, binding = 11) readonly buffer DamasciumSections { FarPlace damascium_sections[]; };
uint damascium_quad;
#ifdef DAMASCIUM_LISTED
layout(std430, binding = 12) readonly buffer DamasciumList { uint damascium_list[]; };
#include "probe.glsl"
// PerPixel has another answer for this, and for damascium_isNear
uint damascium_listed() {
	return damascium_list[gl_VertexID >> 2];
}
#endif
uniform ivec3 damascium_CameraBlock;
uniform vec3 damascium_CameraOffset;
uniform bool damascium_IsTextured;
#ifdef PLANTS
uniform float damascium_Fine; // see farGrowth
#endif
#ifdef SHARED
uniform vec4 damascium_Ring; // where its first and its last pixels are, how high the sea lies above the camera, and its turn. Or all 0
bool damascium_isShared;
#endif
#ifdef CUT
uniform float damascium_CutEnd; // how many blocks away along each axis
#endif
uniform float damascium_Seam; // by which angle faces reach over their edges

// As in FarQuads, a byte for each corner: at which ends of both axes it is, and the push to the side
const uint damascium_corners[6] = uint[6](0xCC4E47C5u, 0xC5474ECCu, 0x35171E3Cu, 0x3C1E1735u, 0xD25371F0u, 0xF07153D2u);

uvec4 iris_Place;
vec4 iris_Color;
uvec4 iris_Extra;
vec3 damascium_from;
#ifdef CLEAR
// Opposite corners. Neighbours get the same numbers for what they share, so the shader must not reorder any of this
precise vec3 damascium_low;
precise vec3 damascium_high;
#endif
uvec2 damascium_end; // at which ends of the face the corner is
vec2 damascium_onFace; // in blocks
uvec2 damascium_pattern; // for pattern.glsl
uint damascium_texture;
bool damascium_gone;

// What all corners of the face have in common
FarEntry damascium_face;
FarPlace damascium_section;
uint damascium_side;
uvec4 damascium_part; // which blocks of the face are drawn: the first one along both axes, and how many
bool damascium_isCut; // see DistantInputs.nearby
bool damascium_isTextured;
vec4 damascium_color;
#ifdef PLANTS
float damascium_growth;
#endif

// Whether the blocks themselves are drawn. See docs/proof/horizon.md, 3
bool damascium_isNear(ivec3 corner, uint side) {
	FarPlace first = damascium_sections[0];
	if (first.corner.y == 0) {
		return false;
	}
	int bit = farBit(farSection(corner, side), first, damascium_sections[first.corner.x]);
	return bit >= 0 && farIsSet(damascium_sections[first.corner.x + 1 + (bit >> 7)], uint(bit));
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

#ifdef CUT
// As FarTerrain.parts expects it: 4 times 4 parts, which end where a multiple of 4 blocks does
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
#ifdef DAMASCIUM_LISTED
	damascium_quad = damascium_Probing ? 0u : damascium_listed();
#else
	damascium_quad = uint(gl_VertexID) >> 2;
#endif
	damascium_face = damascium_entries[damascium_quad];
	damascium_section = damascium_sections[damascium_blocks[damascium_quad >> 5].words[3] & 0xFFFFFFu];
	uint second = damascium_face.words[1];
	uint third = damascium_face.words[2];
	uint side = farSide(third);
	damascium_side = side;
	damascium_isTextured = (damascium_section.about & FAR_TEXTURED) != 0u;
	damascium_gone = side == FAR_REST;
#ifdef DAMASCIUM_LISTED
	damascium_gone = damascium_gone || (damascium_section.about & FAR_LISTED) == 0u;
#endif
	damascium_onFace = vec2(0.0);
	damascium_pattern = uvec2(0u);
	damascium_texture = 0u;
	damascium_isCut = false;
	if (side >= FAR_WHOLE) {
#ifdef CUT
		damascium_gone = damascium_gone || gl_InstanceID != 0;
#endif
		return;
	}
	ivec3 inTile = ivec3(farPlace(damascium_face.words[0], second));
	ivec3 lowest = damascium_section.corner + inTile;
	damascium_gone = damascium_gone || farIsFiner(damascium_section, inTile, side) || damascium_isReplaced(lowest, side);
	uvec2 size = uvec2(second >> 16, third & 0xFFFFu);
#ifdef SHARED
	vec3 first = vec3(lowest - damascium_CameraBlock) - damascium_CameraOffset;
	vec3 last = first + vec3(farSize(side, size.x, size.y));
	damascium_gone = damascium_gone || damascium_isShared && length(max(abs(first.xz), abs(last.xz))) < damascium_Ring.x;
#endif
	damascium_part = uvec4(0u, 0u, size);
#ifdef CUT
	damascium_cut(uvec3(inTile), side, size, vec3(lowest - damascium_CameraBlock) - damascium_CameraOffset);
#endif
	iris_Extra = uvec4(third >> 24 & 31u, side, 0u, 0u);
#ifdef CLEAR
	ivec3 begin = lowest - damascium_CameraBlock;
	vec3 drop = vec3(0.0, damascium_isTextured && side == FAR_UP && iris_Extra.x == FAR_WATER ? FAR_ABOVE_WATER : 0.0, 0.0);
	damascium_low = vec3(begin) - damascium_CameraOffset - drop;
	damascium_high = vec3(begin + ivec3(farSize(side, size.x, size.y))) - damascium_CameraOffset - drop;
#endif
	damascium_color = unpackUnorm4x8(damascium_face.words[3]);
	if (damascium_isTextured) {
		uint look = damascium_face.words[4]; // the texture, and what stands around the face
		damascium_texture = look & 0xFFFFu;
#ifndef DAMASCIUM_STILL
		// Packs only know one color for all of it
		damascium_color.rgb *= 1.0 - farDarkness(look >> 16, 0.5 * vec2(size), vec2(size), vec2(size));
#endif
#ifndef PLANTS
		look = damascium_IsTextured ? look : look & 0xFF0000u;
#endif
		damascium_pattern = uvec2(second >> 16 | third << 16, look | side << 24);
	}
#ifdef PLANTS
	damascium_growth = farGrowth(length(vec3(lowest - damascium_CameraBlock) - damascium_CameraOffset), damascium_Fine);
	damascium_gone = damascium_gone || !farStays(lowest, vec2(size), damascium_growth, 0.0);
#endif
}

// PerPixel reads it only once
void damascium_findFace() {
	damascium_readFace();
}

void damascium_inputs() {
	damascium_findFace();
	uint corner = uint(gl_VertexID & 3);
	uint side = damascium_side;
	uvec3 place;
	uint how = 0u;
	if (side < FAR_WHOLE) {
		// Blocks nearby have no push, and water would be seen twice where two faces overlap
		bool isPushed = !damascium_isCut && !(damascium_isTextured && damascium_color.a < 1.0);
		how = damascium_corners[side] >> (corner * 8u) & (isPushed ? 255u : 3u);
		uvec2 end = uvec2(how & 1u, how >> 1 & 1u);
		uvec2 onFace = damascium_part.xy + end * damascium_part.zw;
		place = farPlace(damascium_face.words[0], damascium_face.words[1]) + farSize(side, onFace.x, onFace.y);
		damascium_end = end;
		iris_Place = uvec4(place, (damascium_face.words[2] >> 16 & 0xFFu) | (how >> 2 & 0x3Fu) << 8);
		iris_Color = !damascium_isTextured && side > 1u && end.y != 0u ? unpackUnorm4x8(damascium_face.words[4]) : damascium_color;
		if (damascium_isTextured) {
			damascium_onFace = vec2(onFace);
		}
	} else {
		FarEntry own = damascium_entries[damascium_quad + (side == FAR_WHOLE ? corner : 0u)];
		place = farPlace(own.words[0], own.words[1]);
		damascium_gone = damascium_gone || damascium_isReplaced(damascium_section.corner + ivec3(place), side);
		iris_Place = uvec4(place, own.words[1] >> 16);
		iris_Color = unpackUnorm4x8(own.words[3]);
		uint fifth = own.words[4];
		iris_Extra = uvec4(fifth, fifth >> 8, fifth >> 16, fifth >> 24) & 0xFFu;
	}
	precise vec3 position = vec3(damascium_section.corner - damascium_CameraBlock + ivec3(place))
		+ (vec3(iris_push(iris_Place.w >> 8), 0.0, iris_push(iris_Place.w >> 12)) - damascium_CameraOffset);
	if (damascium_isTextured && side == FAR_UP && iris_Extra.x == FAR_WATER) {
		position.y -= FAR_ABOVE_WATER;
	}
	if (damascium_Seam > 0.0 && damascium_isTextured && side < FAR_WHOLE && !damascium_isCut) {
		position += damascium_overlap(position, side, how & 1u, how >> 1 & 1u);
	}
	damascium_from = position;
#ifdef PLANTS
	// The sheet goes through the middle of the blocks and not along their side
	damascium_from -= vec3(iris_Extra.y == 5u, 0.0, iris_Extra.y == 3u) * 0.5;
	damascium_from += damascium_growth * (vec3(farSize(side, 1u, 0u)) * (float(how & 1u) - 0.5) + vec3(0.0, float(how >> 1 & 1u), 0.0));
#endif
#ifdef DAMASCIUM_LISTED
	if (damascium_Probing) {
		damascium_from = damascium_Probes[gl_VertexID].xyz;
	}
#endif
}

vec4 iris_vertex() {
	return vec4(damascium_from, 1.0);
}

void damascium_hide() {
	if (damascium_gone) {
		gl_Position = vec4(0.0, 0.0, 0.0, 1.0);
	}
}
#ifdef DAMASCIUM_STILL
void damascium_outputs() {
	damascium_hide();
}
#else
#ifdef DAMASCIUM_LISTED
#include "feedback.glsl"
#else
void damascium_outputs() {
	damascium_hide();
}
#endif
#endif
