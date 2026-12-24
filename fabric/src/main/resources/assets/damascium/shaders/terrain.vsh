// Places the corners of the terrain. One program per use, chosen by these switches:
// LISTED   the quads come from the list that pick.csh has written, instead of a draw per section
// CHANGED  some quads of that list may be gone since
// FLOWERS  and
// WATER    quads that stand for both sides of a plane, for flat plants and for the surface of liquids
// CLEAR    everything lies in front of the fog
// OLD      OpenGL 3.3
#if defined(LISTED) || defined(FLOWERS) || defined(WATER)
#include "corners.glsl"
#endif
#ifdef LISTED
// Every four vertices are the next quad of the list
layout(std430, binding = 1) readonly buffer Blocks { ivec4 blocks[]; };
layout(std430, binding = 2) readonly buffer List { uint list[]; };
#ifdef CHANGED
layout(std430, binding = 3) readonly buffer Visible { uint visible[]; }; // loses the bits of removed quads
#endif
#else
layout(location = 0) in uvec4 stored;
#ifdef OLD
// Where every 32 quads are. See docs/PROOF.md, lemma 29
uniform isamplerBuffer Origins;
#else
// One instance per section
layout(location = 1) in ivec3 origin;
#endif
#endif
#include "colour.glsl"

uniform mat4 ViewProjection;
uniform vec2 DepthOf; // see docs/PROOF.md
uniform ivec3 CameraBlock;
uniform vec3 CameraOffset;
#if defined(FLOWERS) || defined(WATER)
uniform vec3 Eye; // from the camera
#endif
uniform int FogShape;
uniform sampler2D Sampler2;
uniform vec4 ColorModulator;

// Different programs draw the same face: it has to lie at the same place, and to have its holes there too
invariant gl_Position;
#ifdef CLEAR
invariant out vec3 vertexColor;
#else
invariant out float vertexDistance;
invariant out vec4 vertexColor;
#endif
invariant out vec2 texCoord0;

// In steps of 1/2048 blocks, from 8 blocks before the section
ivec3 place(uvec4 corner) {
	return ivec3(corner.x & 0xFFFFu, corner.x >> 16, corner.y & 0xFFFFu);
}

#if defined(FLOWERS) || defined(WATER)
// A quad that stands for both sides of a plane shows the one the eye is on. See docs/PROOF.md, lemma 16
uvec4 facing(uvec4 corner, uint quad, uint i, ivec3 origin) {
	uvec4 a = CORNER(quad * 4u);
	uvec4 b = CORNER(quad * 4u + 1u);
	uvec4 c = CORNER(quad * 4u + 2u);
	if ((a.z | b.z | c.z | CORNER(quad * 4u + 3u).z) >> 24 != 0u) {
		return corner;
	}
	ivec3 at = place(a);
	ivec3 u = place(b) - at;
	ivec3 v = place(c) - at;
	ivec3 normal = ivec3(u.y * v.z - u.z * v.y, u.z * v.x - u.x * v.z, u.x * v.y - u.y * v.x);
	vec3 eye = vec3((CameraBlock - origin) * 2048 + 16384 - at) + (CameraOffset + Eye) * 2048.0;
	if (dot(vec3(normal), eye) < 0.0) {
#ifdef FLOWERS
		uvec4 other = CORNER(quad * 4u + 3u - i);
		corner.x = other.x;
		corner.y = (corner.y & 0xFFFF0000u) | (other.y & 0xFFFFu);
#else
		corner = CORNER(quad * 4u + ((4u - i) & 3u));
#endif
	}
	corner.z |= 0xFF000000u;
	return corner;
}
#endif

void main() {
#ifdef LISTED
	uint quad = list[gl_VertexID >> 2];
#ifdef CHANGED
	if (((visible[quad >> 5] >> (quad & 31u)) & 1u) == 0u) {
		gl_Position = vec4(0.0, 0.0, 0.0, 1.0);
		texCoord0 = vec2(0.0);
#ifdef CLEAR
		vertexColor = vec3(0.0);
#else
		vertexDistance = 0.0;
		vertexColor = vec4(0.0);
#endif
		return;
	}
#endif
	uvec4 corner = CORNER(quad * 4u + uint(gl_VertexID & 3));
	ivec3 origin = blocks[quad >> 5].xyz;
#else
	uint quad = uint(gl_VertexID) >> 2;
	uvec4 corner = stored;
#ifdef OLD
	ivec3 origin = texelFetch(Origins, int(quad >> 5)).xyz;
#endif
#endif
#if defined(FLOWERS) || defined(WATER)
	if (corner.z >> 24 == 0u && corner.z != 0u) {
		corner = facing(corner, quad, uint(gl_VertexID & 3), origin);
	}
#endif
	// Exact but for the last step, so sections that share a corner put it into the same place. See docs/PROOF.md, lemma 28
	vec3 pos = vec3((origin - CameraBlock) * 2048 + place(corner) - 16384) / 2048.0 - CameraOffset;
	gl_Position = ViewProjection * vec4(pos, 1.0);
	if (DepthOf.y < 0.0) {
		gl_Position.z = DepthOf.x * gl_Position.w + DepthOf.y;
	}
	vec2 light = vec2((corner.y >> 16) & 0xFFu, corner.y >> 24) / 256.0;
	vec4 color = colour(corner.z) * textureLod(Sampler2, clamp(light, vec2(0.5 / 16.0), vec2(15.5 / 16.0)), 0.0) * ColorModulator;
	texCoord0 = vec2(corner.w & 0xFFFFu, corner.w >> 16) / 65536.0;
#ifdef CLEAR
	vertexColor = color.rgb;
#else
	vertexDistance = FogShape == 0 ? length(pos) : max(length(pos.xz), abs(pos.y));
	vertexColor = color;
#endif
}
