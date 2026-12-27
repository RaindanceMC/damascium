// Where a shader pack gets the corners of the terrain from, see terrain.vsh for how a quad is written down. What the pack wants to know
// beyond them follows from the four corners, so only the mark has to be stored for it.
layout(std430, binding = 9) readonly buffer DamasciumHeads { uint damascium_heads[]; };
layout(std430, binding = 10) readonly buffer DamasciumRest { uint damascium_rest[]; };
layout(std430, binding = 11) readonly buffer DamasciumShapes { uvec4 damascium_shapes[]; };
layout(std430, binding = 12) readonly buffer DamasciumMarks { uint damascium_marks[]; };
#ifdef DAMASCIUM_PLACED
layout(location = 0) in ivec4 damascium_section; // without lists every instance is a section
#else
layout(std430, binding = 13) readonly buffer DamasciumBlocks { ivec4 damascium_blocks[]; };
#endif
#ifndef DAMASCIUM_SHADOW
layout(std430, binding = 14) readonly buffer DamasciumList { uint damascium_list[]; };
layout(std430, binding = 15) readonly buffer DamasciumVisible { uint damascium_visible[]; }; // removed quads lose their bit
uniform int damascium_Reading; // 0 for quads in their order, 1 for those of a list, 2 for a list with some that are gone
#endif
uniform ivec3 damascium_CameraBlock;
uniform vec3 damascium_CameraOffset;
uniform bool damascium_ShadeApart;

vec3 iris_Position;
vec4 iris_Color;
vec2 iris_UV0;
ivec2 iris_UV2;
vec3 iris_Normal;
vec4 mc_Entity;
vec4 mc_midTexCoord;
vec4 at_tangent;
vec4 at_midBlock;

bool damascium_gone = false;
vec3 damascium_from; // the pack may write over the other one
uint damascium_quad;
#ifndef DAMASCIUM_SHADOW
#ifdef DAMASCIUM_FEEDBACK
#include "feedback.glsl"
#endif
#endif

uvec4 damascium_cornerOf(uvec4 quad, int i) {
	bool isFine = quad.x >> 31 != 0u;
	uint color = isFine ? 0u : quad.w >> 16;
	uint shape = color == 0xFFFFu ? quad.y : quad.x >> 12 & 0x7FFFFu;
	uvec4 corner = damascium_shapes[16384u + shape * 4u + uint(i)];
	uvec3 block = (uvec3(quad.x, quad.x >> 4, quad.x >> 8) & 15u) << 11;
	corner.x = (corner.x + block.x & 0xFFFFu) | (corner.x >> 16) + block.y << 16;
	corner.y = (corner.y + block.z & 0xFFFFu) | (corner.y & 0xFFFF0000u);
	if (color != 0xFFFFu) {
		if (isFine) {
			corner.y |= quad[2 + (i >> 1)] >> 16 * (i & 1) << 16;
		} else {
			uint light = i < 2 ? quad.z >> 12 * i : i == 2 ? quad.w : quad.z >> 24 | (quad.w >> 12 & 15u) << 8;
			corner.y |= (light & 63u) << 18 | (light >> 6 & 63u) << 26;
		}
		uint tint = color == 0u ? 0xFFFFFFu : damascium_shapes[color >> 2][color & 3u];
		corner.z = tint | (quad.y >> 8 * i & 0xFFu) << 24;
	}
	return corner;
}

vec3 damascium_place(uvec4 corner) {
	return vec3(corner.x & 0xFFFFu, corner.x >> 16, corner.y & 0xFFFFu) / 2048.0 - 8.0;
}

vec2 damascium_uv(uvec4 corner) {
	return vec2(corner.w & 0xFFFFu, corner.w >> 16) / 65536.0;
}

vec3 damascium_direction(vec3 any) {
	float size = dot(any, any);
	return size > 0.0 ? any * inversesqrt(size) : vec3(0.0);
}

void damascium_inputs() {
	uint number = uint(gl_VertexID) >> 2;
#ifndef DAMASCIUM_SHADOW
	if (damascium_Reading > 0) {
		number = damascium_list[number];
		damascium_gone = damascium_Reading > 1 && (damascium_visible[number >> 5] >> (number & 31u) & 1u) == 0u;
	}
#endif
	uvec4 quad = uvec4(damascium_heads[number], damascium_rest[3u * number], damascium_rest[3u * number + 1u], damascium_rest[3u * number + 2u]);
	uvec4 cornerA = damascium_cornerOf(quad, 0);
	uvec4 cornerB = damascium_cornerOf(quad, 1);
	uvec4 cornerC = damascium_cornerOf(quad, 2);
	uvec4 cornerD = damascium_cornerOf(quad, 3);
	int at = gl_VertexID & 3;
	uvec4 corner = at == 0 ? cornerA : at == 1 ? cornerB : at == 2 ? cornerC : cornerD;
	vec3 a = damascium_place(cornerA);
	vec3 b = damascium_place(cornerB);
	vec3 c = damascium_place(cornerC);
	vec3 d = damascium_place(cornerD);
	vec3 here = damascium_place(corner);
#ifdef DAMASCIUM_PLACED
	ivec3 section = damascium_section.xyz;
#else
	ivec3 section = damascium_blocks[number >> 5].xyz;
#endif
	precise vec3 position = vec3(section - damascium_CameraBlock) + here - damascium_CameraOffset; // docs/PROOF.md, lemma 28
	iris_Position = position;
	damascium_from = position;
	damascium_quad = number;
	float shade = float(corner.z >> 24) / 255.0;
	vec3 color = unpackUnorm4x8(corner.z).rgb;
	iris_Color = damascium_ShadeApart ? vec4(color, shade) : vec4(color * shade, 1.0);
	iris_UV0 = damascium_uv(corner);
	iris_UV2 = ivec2((corner.y >> 16) & 0xFFu, corner.y >> 24);
	iris_Normal = damascium_direction(cross(c - a, d - b));

	vec2 uvA = damascium_uv(cornerA);
	vec2 uvB = damascium_uv(cornerB);
	vec2 uvC = damascium_uv(cornerC);
	mc_midTexCoord = vec4((uvA + uvB + uvC + damascium_uv(cornerD)) * 0.25, 0.0, 1.0);
	vec2 alongB = uvB - uvA;
	vec2 alongC = uvC - uvA;
	float turn = alongB.x * alongC.y - alongC.x * alongB.y < 0.0 ? -1.0 : 1.0;
	vec3 tangent = damascium_direction(turn * (alongC.y * (b - a) - alongB.y * (c - a)));
	vec3 bitangent = turn * (alongB.x * (c - a) - alongC.x * (b - a));
	at_tangent = vec4(tangent, dot(bitangent, cross(tangent, iris_Normal)) < 0.0 ? -1.0 : 1.0);

	uint mark = damascium_marks[number];
	mc_Entity = iris_blockOf(mark);
	at_midBlock = iris_middleOf(mark, here);
}

void damascium_outputs() {
	if (damascium_gone) {
		gl_Position = vec4(0.0, 0.0, 0.0, 1.0);
		return;
	}
#ifndef DAMASCIUM_SHADOW
#ifdef DAMASCIUM_FEEDBACK
	damascium_report(damascium_from, damascium_quad);
#endif
#endif
}
