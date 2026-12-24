// Where a shader pack gets the corners of the terrain from. What it wants to know beyond them follows from the four corners
// of the quad, so only the mark has to be stored for it.
#ifdef DAMASCIUM_TEXELS
uniform usamplerBuffer damascium_Corners;
uvec4 damascium_corner(uint i) { return texelFetch(damascium_Corners, int(i)); }
#else
layout(std430, binding = 9) readonly buffer DamasciumCorners { uvec4 damascium_corners[]; };
uvec4 damascium_corner(uint i) { return damascium_corners[i]; }
#endif
layout(std430, binding = 10) readonly buffer DamasciumBlocks { ivec4 damascium_blocks[]; };
layout(std430, binding = 11) readonly buffer DamasciumMarks { uint damascium_marks[]; };
#ifdef DAMASCIUM_LISTED
layout(std430, binding = 12) readonly buffer DamasciumList { uint damascium_list[]; };
layout(std430, binding = 13) readonly buffer DamasciumVisible { uint damascium_visible[]; }; // loses the bits of removed quads
uniform bool damascium_Changed;
#endif
uniform ivec3 damascium_CameraBlock;
uniform vec3 damascium_CameraOffset;
struct DamasciumCorner { uvec4 before, after; }; // each a place as floats and the name of the quad
layout(std430, binding = 14) buffer DamasciumMoved {
	uint damascium_moved, damascium_cut, damascium_apart[2];
	DamasciumCorner damascium_turned[]; // as FaceTilt reads them
};
#ifndef DAMASCIUM_SHADOW
uniform mat4 damascium_Back; // from gl_Position to where the corner was
uniform vec2 damascium_Reported; // how far a corner has to move to say so: blocks, and blocks per block of distance
#endif
#ifdef DAMASCIUM_LISTED
const uint damascium_spacing = 8191u; // as in FaceTilt
const uint damascium_places = 256u;
uniform mat4 damascium_Straight; // from x, y and w of gl_Position to where the corner is
uniform int damascium_Turn; // which quads write down what becomes of them
uniform int damascium_Layer;
uint damascium_quad;
#endif

vec3 iris_Position;
vec4 iris_Color;
vec2 iris_UV0;
ivec2 iris_UV2;
vec3 iris_Normal;
vec4 mc_Entity;
vec4 mc_midTexCoord;
vec4 at_tangent;
vec4 at_midBlock;

vec3 damascium_from;
bool damascium_gone = false;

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
#ifdef DAMASCIUM_LISTED
	uint quad = damascium_list[gl_VertexID >> 2];
	damascium_quad = quad;
	damascium_gone = damascium_Changed && ((damascium_visible[quad >> 5] >> (quad & 31u)) & 1u) == 0u;
#else
	uint quad = uint(gl_VertexID) >> 2;
#endif
	uvec4 cornerA = damascium_corner(quad * 4u);
	uvec4 cornerB = damascium_corner(quad * 4u + 1u);
	uvec4 cornerC = damascium_corner(quad * 4u + 2u);
	uvec4 cornerD = damascium_corner(quad * 4u + 3u);
	uvec4 corner = damascium_corner(quad * 4u + uint(gl_VertexID & 3));
	vec3 a = damascium_place(cornerA);
	vec3 b = damascium_place(cornerB);
	vec3 c = damascium_place(cornerC);
	vec3 d = damascium_place(cornerD);
	vec3 here = damascium_place(corner);
	precise vec3 position = vec3(damascium_blocks[quad >> 5].xyz - damascium_CameraBlock) + here - damascium_CameraOffset; // docs/PROOF.md, lemma 28
	iris_Position = position;
	damascium_from = position;
	iris_Color = unpackUnorm4x8(corner.z);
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

	uint mark = damascium_marks[quad];
	mc_Entity = iris_blockOf(mark);
	at_midBlock = iris_middleOf(mark, here);
}

void damascium_outputs() {
	if (damascium_gone) {
		gl_Position = vec4(0.0, 0.0, 0.0, 1.0);
		return;
	}
#ifndef DAMASCIUM_SHADOW
	if (gl_Position.w > 0.0) {
		vec4 back = damascium_Back * gl_Position;
		vec3 way = abs(back.xyz / back.w - damascium_from);
		float moved = max(max(way.x, way.y), way.z) - damascium_Reported.y * gl_Position.w;
		if (moved > damascium_Reported.x) {
			atomicMax(damascium_moved, uint(min(moved, 1000.0) * 1024.0) + 1u);
		}
#ifdef DAMASCIUM_LISTED
		if (damascium_quad % damascium_spacing == uint(damascium_Turn)) {
			vec3 now = (damascium_Straight * vec4(gl_Position.xyw, 1.0)).xyz;
			uint place = damascium_quad / damascium_spacing % damascium_places * 4u + uint(gl_VertexID & 3);
			uint name = damascium_quad << 2 | uint(damascium_Layer) + 1u;
			damascium_turned[place] = DamasciumCorner(uvec4(floatBitsToUint(damascium_from), name), uvec4(floatBitsToUint(now), name));
		}
#endif
	}
#else
	// Almost closer to the light than the map begins
	if (gl_Position.z < -0.9 * gl_Position.w) {
		damascium_cut = 1u;
	}
#endif
}
