#version 330
#extension GL_ARB_separate_shader_objects : require

// Places the corners of far terrain and lights them like Minecraft does. See docs/proof/horizon.md
// PLANTS  the faces are sheets with holes
// CLEAR   what is behind them shines through
// AIR     the light of the sky and the air change colors
// BORDER  they reach further over their edges, by an eighth of a pixel. Water nearby ends up to that much too early where Minecraft does
//         not know the chunk across the corner

#include <minecraft:globals.glsl>
#include <minecraft:projection.glsl>
#include <minecraft:sample_lightmap.glsl>
#include <minecraft:terrainglobals.glsl>

layout(location = 0) in ivec4 Place; // where the corner stands that the places are counted from, in the world. For the last number see isFiner

layout(std140) uniform Far {
	vec4 Grade; // for the pixels, as the waves
	vec4 Waves[3];
	vec2 Water;
	float Seam; // by which angle faces reach over their edges
	float Fine; // see growthOf
	ivec4 NearStart; // the lowest of the near sections, and how many there are along x and z
	int NearHeight;
	int IsTextured;
};

uniform usamplerBuffer TerrainVertexBuffer; // the first four numbers of each entry, as written by FarQuads
uniform usamplerBuffer FarLooks; // and the last one: the texture, and what stands around the face
uniform usamplerBuffer FarNear; // a bit for each section that is drawn from its blocks, see NearSections
uniform samplerBuffer FarTextures; // where each one is in the atlas, and what makes it 1 on average
#ifndef OIT_ALPHA_ONLY
uniform sampler2D Sampler2;
#endif

layout(location = 0) out vec3 from; // the camera
layout(location = 1) out vec2 onFace; // in blocks
layout(location = 2) flat out vec4 vertexColor;
layout(location = 3) flat out uvec2 pattern; // the size of the face, then its texture, what stands around it and its side
layout(location = 4) flat out vec4 area;
layout(location = 5) flat out vec4 perMean;
layout(location = 6) flat out float isWater;
#ifdef CLEAR
// The plane of the face along its axis, and where in there it begins and ends
layout(location = 7) flat out float plane;
layout(location = 8) flat out vec4 ends;
#endif

#ifdef AIR
#include "mood.glsl"
layout(location = 9) flat out float underneath; // how much of the sky is there
#endif

// Two pipelines draw the same faces with improved transparency
invariant gl_Position;

const uint UP = 1u;
const uint SOUTH = 3u;
const uint EAST = 5u;
const uint WHOLE = 6u; // no side
const uint WATER = 12u;
const float ABOVE_WATER = 1.0 / 9.0; // it does not fill its blocks
const float MOST_OVERLAP = 1.0 / 64.0;
#ifdef BORDER
const float WIDER = 8.0;
#else
const float WIDER = 1.0;
#endif

// As in FarQuads, a byte for each corner. The lowest two bits say at which ends of both axes it is
const uint CORNERS[6] = uint[6](0xCC4E47C5u, 0xC5474ECCu, 0x35171E3Cu, 0x3C1E1735u, 0xD25371F0u, 0xF07153D2u);

uvec3 sizeOf(uint side, uint along, uint across) {
	return side < 2u ? uvec3(along, 0u, across) : side < 4u ? uvec3(along, across, 0u) : uvec3(0u, across, along);
}

// A block behind a face whose lowest corner is there. Those that look up, south or east stand at the end of theirs
ivec3 behind(ivec3 corner, uint side) {
	return corner - ivec3(side == EAST, side == UP, side == SOUTH);
}

// Whether finer tiles are drawn there, see FarTerrain.list. The corner is counted from Place
bool isFiner(ivec3 corner, uint side) {
	uvec2 part = uvec2(behind(corner, side).xz >> (Place.w >> 8 & 31));
	return (uint(Place.w) >> 16 >> (part.y * 4u + part.x & 15u) & 1u) != 0u;
}

// Whether the blocks themselves are drawn. See docs/proof/horizon.md, 3
bool isNear(ivec3 corner, uint side) {
	uvec3 cell = uvec3((behind(corner, side) >> 4) - NearStart.xyz);
	uvec3 size = uvec3(NearStart.w, NearHeight, NearStart.w);
	if (any(greaterThanEqual(cell, size))) {
		return false;
	}
	uint bit = (cell.z * size.x + cell.x) * size.y + cell.y;
	return (texelFetch(FarNear, 4 + int(bit >> 5)).r >> (bit & 31u) & 1u) != 0u;
}

// Large faces and small ones beside them share an edge, but no corners. See docs/proof/horizon.md, 4
vec3 overlap(vec3 at, uint side, uint along, uint across) {
	vec3 inPlane = vec3(sizeOf(side, 1u, 1u));
	vec3 outwards = inPlane * (2.0 * vec3(sizeOf(side, along, across)) - 1.0);
	float away = length(at);
	float above = dot(at, 1.0 - inPlane);
	vec3 more = WIDER * Seam * away * sqrt(at * at + above * above) / max(abs(above), 1e-3);
	return outwards * min(more, away * MOST_OVERLAP);
}

#ifdef PLANTS
// Plants stop shrinking at a distance of so many blocks. Beyond that some of them grow, and the others are left out. See
// docs/proof/horizon.md, 5
float growthOf(float away) {
	return max(away / Fine - 1.0, 0.0);
}

bool stays(ivec3 corner, vec2 size, float growth) {
	uvec3 seed = uvec3(corner) * uvec3(0x8DA6B343u, 0xD8163841u, 0xCB1AB31Fu);
	uint number = seed.x ^ seed.y ^ seed.z;
	number = (number ^ number >> 15) * 0x2C1B3C6Du;
	number = (number ^ number >> 12) * 0x297A2D39u;
	number ^= number >> 15;
	return float(number >> 8) / 16777216.0 < size.x * size.y / ((size.x + growth) * (size.y + growth));
}
#endif

vec4 unpacked(uint color) {
	return vec4(color & 0xFFu, color >> 8 & 0xFFu, color >> 16 & 0xFFu, color >> 24) / 255.0;
}

void main() {
	int entry = gl_VertexIndex >> 2;
	uvec4 words = texelFetch(TerrainVertexBuffer, entry);
	uint side = words.z >> 29;
	uvec3 place = uvec3(words.x & 0xFFFFu, words.x >> 16, words.y & 0xFFFFu);
	ivec3 corner = Place.xyz + ivec3(place);
	bool isGone = side >= WHOLE || isFiner(ivec3(place), side) || isNear(corner, side);
	side = min(side, 5u);
	uint how = CORNERS[side] >> 8 * (gl_VertexIndex & 3);
	uvec2 end = uvec2(how & 1u, how >> 1 & 1u);
	uvec2 size = uvec2(words.y >> 16, words.z & 0xFFFFu);
	bool wet = (words.z >> 24 & 31u) == WATER;
	isWater = wet ? 1.0 : 0.0;

	vec3 low = vec3(corner - CameraBlockPos) + CameraOffset;
	low.y -= wet && side == UP ? ABOVE_WATER : 0.0;
	from = vec3(corner + ivec3(sizeOf(side, end.x * size.x, end.y * size.y)) - CameraBlockPos) + CameraOffset;
	from.y -= wet && side == UP ? ABOVE_WATER : 0.0;
#ifdef CLEAR
	vec3 high = low + vec3(sizeOf(side, size.x, size.y));
	plane = side < 2u ? low.y : side < 4u ? low.z : low.x;
	ends = side < 2u ? vec4(low.xz, high.xz) : side < 4u ? vec4(low.xy, high.xy) : vec4(low.zy, high.zy);
#endif
	from += Seam > 0.0 ? overlap(from, side, end.x, end.y) : vec3(0.0);
#ifdef PLANTS
	// The sheet goes through the middle of the blocks and not along their side
	from -= vec3(side == EAST, 0.0, side == SOUTH) * 0.5;
	float growth = growthOf(length(low));
	isGone = isGone || !stays(corner, vec2(size), growth);
	from += growth * (vec3(sizeOf(side, 1u, 0u)) * (vec2(end).x - 0.5) + vec3(0.0, float(end.y), 0.0));
#endif
	onFace = vec2(end * size);

	uint look = texelFetch(FarLooks, entry).r;
#ifndef PLANTS
	look = IsTextured != 0 ? look : look & 0xFF0000u;
#endif
	pattern = uvec2(size.x | size.y << 16, (look & 0xFFFFFFu) | side << 24);
	// The third part of each is for shader packs
	int texture = 3 * int(look & 0xFFFFu);
	area = texelFetch(FarTextures, texture);
	perMean = texelFetch(FarTextures, texture + 1);
	vertexColor = unpacked(words.w);
	uint light = words.z >> 16 & 0xFFu;
#ifdef AIR
	vec2 of = vec2(light >> 4, light & 15u) / 15.0;
	underneath = smoothstep(0.7, 1.0, of.y) * (1.0 - LampsHide * smoothstep(0.3, 0.9, of.x));
#endif
#ifndef OIT_ALPHA_ONLY
	vertexColor *= sample_lightmap(Sampler2, ivec2(light >> 4, light & 15u) * 16);
#endif
	gl_Position = isGone ? vec4(0.0, 0.0, 0.0, 1.0) : ProjMat * ModelViewMat * vec4(from, 1.0);
}
