// Where a shader pack gets the corners of the terrain of Distant Horizons from. See docs/proof/far.md
#include "far.glsl"
layout(std430, binding = 9) readonly buffer DamasciumEntries { FarEntry damascium_entries[]; };
layout(std430, binding = 10) readonly buffer DamasciumBlocks { FarBlock damascium_blocks[]; };
layout(std430, binding = 11) readonly buffer DamasciumSections { FarPlace damascium_sections[]; };
#ifdef DAMASCIUM_LISTED
layout(std430, binding = 12) readonly buffer DamasciumList { uint damascium_list[]; };
uint damascium_quad;
#endif
uniform ivec3 damascium_CameraBlock;
uniform vec3 damascium_CameraOffset;

// As in FarQuads, a byte for each corner: at which ends of both axes it is, and the push to the side
const uint damascium_corners[6] = uint[6](0xCC4E47C5u, 0xC5474ECCu, 0x35171E3Cu, 0x3C1E1735u, 0xD25371F0u, 0xF07153D2u);

uvec4 iris_Place;
vec4 iris_Color;
uvec4 iris_Extra;
vec3 damascium_from;
uint damascium_texture = 0u;
bool damascium_gone = false;

// Whether the blocks themselves are drawn. See docs/proof/horizon.md, 3
bool damascium_isNear(ivec3 corner, uint side) {
	FarPlace first = damascium_sections[0];
	if (first.corner.y == 0) {
		return false;
	}
	int bit = farBit(farSection(corner, side), first, damascium_sections[first.corner.x]);
	return bit >= 0 && farIsSet(damascium_sections[first.corner.x + 1 + (bit >> 7)], uint(bit));
}

void damascium_inputs() {
	uint corner = uint(gl_VertexID & 3);
#ifdef DAMASCIUM_LISTED
	uint entry = damascium_list[gl_VertexID >> 2];
	damascium_quad = entry;
#else
	uint entry = uint(gl_VertexID) >> 2;
#endif
	uint third = damascium_entries[entry].words[2];
	uint side = farSide(third);
	uint slot = damascium_blocks[entry >> 5].words[3] & 0xFFFFFFu;
	damascium_gone = side == FAR_REST;
#ifdef DAMASCIUM_LISTED
	damascium_gone = damascium_gone || damascium_sections[slot].isListed == 0u;
#endif
	if (side == FAR_WHOLE) {
		entry += corner;
	}
	uint first = damascium_entries[entry].words[0];
	uint second = damascium_entries[entry].words[1];
	uvec3 place = farPlace(first, second);
	damascium_gone = damascium_gone || damascium_isNear(damascium_sections[slot].corner + ivec3(place), side);
	bool isTextured = damascium_sections[slot].isListed == 3u;
	if (side < FAR_WHOLE) {
		uint how = damascium_corners[side] >> (corner * 8u);
		uint along = (how & 1u) * (second >> 16);
		uint across = (how >> 1 & 1u) * (third & 0xFFFFu);
		place += farSize(side, along, across);
		iris_Place = uvec4(place, (third >> 16 & 0xFFu) | (how >> 2 & 0x3Fu) << 8);
		iris_Color = unpackUnorm4x8(damascium_entries[entry].words[!isTextured && side > 1u && (how & 2u) != 0u ? 4 : 3]);
		damascium_texture = isTextured ? damascium_entries[entry].words[4] : 0u;
		iris_Extra = uvec4(third >> 24 & 31u, side, 0u, 0u);
	} else {
		iris_Place = uvec4(place, second >> 16);
		iris_Color = unpackUnorm4x8(damascium_entries[entry].words[3]);
		uint fifth = damascium_entries[entry].words[4];
		iris_Extra = uvec4(fifth, fifth >> 8, fifth >> 16, fifth >> 24) & 0xFFu;
	}
	precise vec3 position = vec3(damascium_sections[slot].corner - damascium_CameraBlock + ivec3(place))
		+ (vec3(iris_push(iris_Place.w >> 8), 0.0, iris_push(iris_Place.w >> 12)) - damascium_CameraOffset);
	if (isTextured && side == FAR_UP && iris_Extra.x == FAR_WATER) {
		position.y -= FAR_ABOVE_WATER;
	}
	damascium_from = position;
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
