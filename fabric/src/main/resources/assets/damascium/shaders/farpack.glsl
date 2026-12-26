// Where a shader pack gets the corners of the terrain of Distant Horizons from. See docs/proof/far.md
#include "far.glsl"
#include "edges.glsl"
// PLANTS  the faces are sheets with holes
layout(std430, binding = 9) readonly buffer DamasciumEntries { FarEntry damascium_entries[]; };
layout(std430, binding = 10) readonly buffer DamasciumBlocks { FarBlock damascium_blocks[]; };
layout(std430, binding = 11) readonly buffer DamasciumSections { FarPlace damascium_sections[]; };
#ifdef DAMASCIUM_LISTED
layout(std430, binding = 12) readonly buffer DamasciumList { uint damascium_list[]; };
uint damascium_quad;
#include "probe.glsl"
#endif
uniform ivec3 damascium_CameraBlock;
uniform vec3 damascium_CameraOffset;
uniform bool damascium_IsTextured;
#ifdef PLANTS
uniform float damascium_Fine; // see farGrowth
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
vec2 damascium_onFace = vec2(0.0); // in blocks
uvec2 damascium_pattern = uvec2(0u); // for pattern.glsl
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

// Large faces and small ones beside them share an edge, but no corners. See docs/proof/horizon.md, 4
vec3 damascium_overlap(vec3 from, uint side, uint along, uint across) {
	vec3 plane = vec3(farSize(side, 1u, 1u));
	vec3 outwards = plane * (2.0 * vec3(farSize(side, along, across)) - 1.0);
	float away = length(from);
	float above = dot(from, 1.0 - plane);
	vec3 more = damascium_Seam * away * sqrt(from * from + above * above) / max(abs(above), 1e-3);
	return outwards * min(more, away * FAR_MOST_OVERLAP);
}

void damascium_inputs() {
	uint corner = uint(gl_VertexID & 3);
#ifdef DAMASCIUM_LISTED
	uint entry = damascium_Probing ? 0u : damascium_list[gl_VertexID >> 2];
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
#ifdef CLEAR
		ivec3 begin = damascium_sections[slot].corner - damascium_CameraBlock + ivec3(place);
		vec3 drop = vec3(0.0, isTextured && side == FAR_UP && (third >> 24 & 31u) == FAR_WATER ? FAR_ABOVE_WATER : 0.0, 0.0);
		damascium_low = vec3(begin) - damascium_CameraOffset - drop;
		damascium_high = vec3(begin + ivec3(farSize(side, second >> 16, third & 0xFFFFu))) - damascium_CameraOffset - drop;
#endif
		place += farSize(side, along, across);
		iris_Place = uvec4(place, (third >> 16 & 0xFFu) | (how >> 2 & 0x3Fu) << 8);
		iris_Color = unpackUnorm4x8(damascium_entries[entry].words[!isTextured && side > 1u && (how & 2u) != 0u ? 4 : 3]);
		if (isTextured) {
			uint look = damascium_entries[entry].words[4]; // the texture, and what stands around the face
			damascium_texture = look & 0xFFFFu;
			vec2 size = vec2(second >> 16, third & 0xFFFFu);
			damascium_onFace = vec2(how & 1u, how >> 1 & 1u) * size;
#ifndef DAMASCIUM_STILL
			// Packs only know one color for all of it
			iris_Color.rgb *= 1.0 - farDarkness(look >> 16, 0.5 * size, size, size);
#endif
#ifndef PLANTS
			look = damascium_IsTextured ? look : look & 0xFF0000u;
#endif
			damascium_pattern = uvec2(second >> 16 | third << 16, look | side << 24);
		}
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
	if (damascium_Seam > 0.0 && isTextured && side < FAR_WHOLE) {
		uint how = damascium_corners[side] >> (corner * 8u);
		position += damascium_overlap(position, side, how & 1u, how >> 1 & 1u);
	}
	damascium_from = position;
#ifdef PLANTS
	// The sheet goes through the middle of the blocks and not along their side
	damascium_from -= vec3(iris_Extra.y == 5u, 0.0, iris_Extra.y == 3u) * 0.5;
	ivec3 lowest = damascium_sections[slot].corner + ivec3(farPlace(first, second));
	float growth = farGrowth(length(vec3(lowest - damascium_CameraBlock) - damascium_CameraOffset), damascium_Fine);
	vec2 size = vec2(second >> 16, third & 0xFFFFu);
	damascium_gone = damascium_gone || !farStays(lowest, size, growth, 0.0);
	vec2 end = damascium_onFace / size;
	damascium_from += growth * (vec3(farSize(side, 1u, 0u)) * (end.x - 0.5) + vec3(0.0, end.y, 0.0));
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
