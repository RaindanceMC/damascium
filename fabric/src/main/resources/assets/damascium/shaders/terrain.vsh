// Places the corners of the terrain. One program per use, chosen by these switches:
// LISTED   the quads come from the list that pick.csh has written, instead of a draw per section
// CHANGED  some quads of that list may be gone since
// FLOWERS  and
// WATER    quads that stand for both sides of a plane, for flat plants and for the surface of liquids
// CLEAR    everything lies in front of the fog
// OLD      OpenGL 3.3
// And what the atmosphere wants, see Mood.java:
// AIR      the light of the sky and the air change colors, for each pixel
// CLOUDED  clouds throw shadows
// MIRROR   water shows the sky
// SWAY     wind moves plants and leaves
// LAMPS    things that are carried around give light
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
#if defined(AIR) || defined(SWAY) || defined(LAMPS)
#include "mood.glsl"
#endif
#if defined(MIRROR) || defined(SWAY)
#include "kinds.glsl"
#endif
#ifdef AIR
out vec3 from;
out vec2 underneath; // how much of the sky is there, and how much of a cloud
#ifdef CLOUDED
#include "clouded.glsl"
#endif
#ifdef MIRROR
flat out float isWater;
#endif
#endif
#ifdef LAMPS
#include "lamps.glsl"
#endif

// In steps of 1/2048 blocks, from 8 blocks before the section
ivec3 place(uvec4 corner) {
	return ivec3(corner.x & 0xFFFFu, corner.x >> 16, corner.y & 0xFFFFu);
}

#ifdef SWAY
#include "sway.glsl"
#endif

#if defined(FLOWERS) || defined(WATER)
// A quad that stands for both sides of a plane shows the one the eye is on. See docs/PROOF.md, lemma 16
uvec4 facing(uvec4 corner, uint quad, uint i, ivec3 origin
#ifdef SWAY
	, Sway sway
#endif
) {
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
#ifdef SWAY
	// The side of where it is now
	eye -= swayed(sway, at) * 2048.0;
	vec3 side = vec3(normal);
	if (sway.kind != 0u) {
		vec3 first = swayed(sway, at) * 2048.0;
		side = cross(vec3(u) + swayed(sway, place(b)) * 2048.0 - first, vec3(v) + swayed(sway, place(c)) * 2048.0 - first);
	}
	if (dot(side, eye) < 0.0) {
#else
	if (dot(vec3(normal), eye) < 0.0) {
#endif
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
#ifdef SWAY
	Sway sway = swayOf(quad, origin, vec3(CameraBlock - origin) + CameraOffset);
#endif
#if defined(FLOWERS) || defined(WATER)
	if (corner.z >> 24 == 0u && corner.z != 0u) {
#ifdef SWAY
		corner = facing(corner, quad, uint(gl_VertexID & 3), origin, sway);
#else
		corner = facing(corner, quad, uint(gl_VertexID & 3), origin);
#endif
	}
#endif
	// Exact but for the last step, so sections that share a corner put it into the same place. See docs/PROOF.md, lemma 28
	vec3 pos = vec3((origin - CameraBlock) * 2048 + place(corner) - 16384) / 2048.0 - CameraOffset;
#ifdef SWAY
	pos += swayed(sway, place(corner));
#endif
	gl_Position = ViewProjection * vec4(pos, 1.0);
	if (DepthOf.y < 0.0) {
		gl_Position.z = DepthOf.x * gl_Position.w + DepthOf.y;
	}
	vec2 light = vec2((corner.y >> 16) & 0xFFu, corner.y >> 24) / 256.0;
#ifdef AIR
	from = pos;
	underneath.x = smoothstep(0.7, 1.0, light.y / 0.9375) * (1.0 - LampsHide * smoothstep(0.3, 0.9, light.x / 0.9375));
#ifdef CLOUDED
	underneath.y = cloudAbove(pos);
#else
	underneath.y = 0.0;
#endif
#ifdef MIRROR
	uint across = uint(gl_VertexID ^ 2) & 3u;
	uvec4 other = CORNER(quad * 4u + across);
	vec2 texel = vec2((corner.w & 0xFFFFu) + (other.w & 0xFFFFu), (corner.w >> 16) + (other.w >> 16)) / 131072.0;
	isWater = kindAt(texel) == 4u ? 1.0 : 0.0;
#endif
#endif
#ifdef LAMPS
	light.x = max(light.x, lampLight(pos) / 16.0);
#endif
	vec4 color = colour(corner.z) * textureLod(Sampler2, clamp(light, vec2(0.5 / 16.0), vec2(15.5 / 16.0)), 0.0) * ColorModulator;
	texCoord0 = vec2(corner.w & 0xFFFFu, corner.w >> 16) / 65536.0;
#ifdef CLEAR
	vertexColor = color.rgb;
#else
	vertexDistance = FogShape == 0 ? length(pos) : max(length(pos.xz), abs(pos.y));
	vertexColor = color;
#endif
}
