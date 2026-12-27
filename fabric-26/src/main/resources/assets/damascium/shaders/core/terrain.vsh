#version 330
#extension GL_ARB_separate_shader_objects : require

// Goes with Minecraft's core/terrain.fsh, changed a little by ShaderEdits, and hands it what Minecraft's own vertex shader would

#include <minecraft:fog.glsl>
#include <minecraft:globals.glsl>
#include <minecraft:projection.glsl>
#include <minecraft:sample_lightmap.glsl>
#include <minecraft:terrainglobals.glsl>

#ifdef LISTED
// Every four corners are the next quad of the list
uniform usamplerBuffer List;
uniform isamplerBuffer Blocks; // where the section of each 32 quads is, in blocks, and when it appeared
#ifdef CHANGED
uniform usamplerBuffer Visible; // one bit per quad, removed ones lose it
#endif
ivec4 Section;
#else
layout(location = 0) in ivec4 Section; // where it is, in blocks, and when it appeared
#endif

layout(std140) uniform Damascium {
	vec3 Eye; // from the camera
	uint Now;
	uint Fade;
	vec2 DepthOf; // depth = x + y / w, see docs/PROOF.md, lemma 22
};

uniform usamplerBuffer Heads; // quads as written by QuadShapes.pack: the first number of each
uniform usamplerBuffer TerrainVertexBuffer; // and the other three
uniform usamplerBuffer Shapes; // colours, then what quads look like in the first block, as written by Quads.corner
#ifndef OIT_ALPHA_ONLY
uniform sampler2D Sampler2;
#endif

layout(location = 0) out float sphericalVertexDistance;
layout(location = 1) out float cylindricalVertexDistance;
layout(location = 2) out vec4 vertexColor;
layout(location = 3) out vec2 texCoord0;
layout(location = 4) out float chunkVisibility;

// What the atmosphere wants, see Mood.java:
// AIR      the light of the sky and the air change colors, for each pixel
// CLOUDED  clouds throw shadows
// MIRROR   water shows the sky
// SWAY     wind moves plants and leaves
// LAMPS    things that are carried around give light
#if defined(AIR) || defined(SWAY) || defined(LAMPS)
#include "mood.glsl"
#endif
#if defined(MIRROR) || defined(SWAY)
#include "kinds.glsl"
#endif
#ifdef AIR
layout(location = 5) out vec3 from;
layout(location = 6) out vec2 underneath; // how much of the sky is there, and how much of a cloud
#ifdef CLOUDED
#include "clouded.glsl"
#endif
#ifdef MIRROR
layout(location = 7) flat out float isWater;
#endif
#endif
#ifdef LAMPS
#include "lamps.glsl"
#endif

// Different programs draw the same face: it has to lie at the same place, and to have its holes there too
invariant gl_Position;
invariant sphericalVertexDistance;
invariant cylindricalVertexDistance;
invariant vertexColor;
invariant texCoord0;
invariant chunkVisibility;

const int FIRST_SHAPE = 16384;
const uint WHOLE = 0xFFFFu;

uvec4 quad; // the one at hand

uvec3 rest(int number) {
	int at = 3 * number;
	uvec4 first = texelFetch(TerrainVertexBuffer, at >> 2);
	int skipped = at & 3;
	if (skipped < 2) {
		return skipped == 0 ? first.xyz : first.yzw;
	}
	uvec4 second = texelFetch(TerrainVertexBuffer, (at >> 2) + 1);
	return skipped == 2 ? uvec3(first.zw, second.x) : uvec3(first.w, second.xy);
}

// What Quads.corner wrote. See docs/PROOF.md, lemma 46
uvec4 cornerOf(int i) {
	bool isFine = quad.x >> 31 != 0u;
	uint color = isFine ? 0u : quad.w >> 16;
	uint shape = color == WHOLE ? quad.y : quad.x >> 12 & 0x7FFFFu;
	uvec4 corner = texelFetch(Shapes, FIRST_SHAPE + int(shape) * 4 + i);
	uvec3 block = (uvec3(quad.x, quad.x >> 4, quad.x >> 8) & 15u) << 11;
	corner.x = (corner.x + block.x & 0xFFFFu) | (corner.x >> 16) + block.y << 16;
	corner.y = (corner.y + block.z & 0xFFFFu) | (corner.y & 0xFFFF0000u);
	if (color != WHOLE) {
		if (isFine) {
			corner.y |= quad[2 + (i >> 1)] >> 16 * (i & 1) << 16;
		} else {
			uint light = i < 2 ? quad.z >> 12 * i : i == 2 ? quad.w : quad.z >> 24 | (quad.w >> 12 & 15u) << 8;
			corner.y |= (light & 63u) << 18 | (light >> 6 & 63u) << 26;
		}
		uint tint = color == 0u ? 0xFFFFFFu : texelFetch(Shapes, int(color >> 2))[color & 3u];
		if (quad.y != 0u && quad.y >> 8 == 0u) {
			// Two sides in one
			corner.z = i == 0 ? tint : i == 1 ? quad.y : 0u;
		} else {
			corner.z = tint | (quad.y >> 8 * i & 0xFFu) << 24;
		}
	}
	return corner;
}

// In steps of 1/2048 block, 8 blocks more than from the origin of the section
ivec3 place(uvec4 corner) {
	return ivec3(corner.x & 0xFFFFu, corner.x >> 16, corner.y & 0xFFFFu);
}

#ifdef SWAY
#define CORNER(at) cornerOf(int(at) & 3)
#include "sway.glsl"
Sway sway; // of the quad at hand
#endif

#if defined(FLOWERS) || defined(WATER)
// A quad that stands for both sides of a plane shows the one the eye is on. See docs/PROOF.md, lemma 16
uvec4 facing(uvec4 corner, int i) {
	uvec4 a = cornerOf(0);
	uvec4 b = cornerOf(1);
	uvec4 c = cornerOf(2);
	if (b.z == 0u || (a.z | b.z | c.z | cornerOf(3).z) >> 24 != 0u) {
		return corner;
	}
	ivec3 at = place(a);
	ivec3 u = place(b) - at;
	ivec3 v = place(c) - at;
	ivec3 normal = ivec3(u.y * v.z - u.z * v.y, u.z * v.x - u.x * v.z, u.x * v.y - u.y * v.x);
	vec3 eye = vec3((CameraBlockPos - Section.xyz) * 2048 + 16384 - at) + (Eye - CameraOffset) * 2048.0;
	vec3 side = vec3(normal);
#ifdef SWAY
	// The side of where it is now
	vec3 first = swayed(sway, at) * 2048.0;
	eye -= first;
	if (sway.kind != 0u) {
		side = cross(vec3(u) + swayed(sway, place(b)) * 2048.0 - first, vec3(v) + swayed(sway, place(c)) * 2048.0 - first);
	}
#endif
	if (dot(side, eye) < 0.0) {
#ifdef FLOWERS
		uvec4 other = cornerOf(3 - i);
		corner.x = other.x;
		corner.y = (corner.y & 0xFFFF0000u) | (other.y & 0xFFFFu);
#else
		corner = cornerOf((BACK - i) & 3);
#endif
	}
	corner.z = a.z | b.z << 24;
	return corner;
}
#endif

void main() {
	int i = gl_VertexIndex & 3;
#ifdef LISTED
	int number = int(texelFetch(List, gl_VertexIndex >> 2).r);
#ifdef CHANGED
	if ((texelFetch(Visible, number >> 5).r >> (number & 31) & 1u) == 0u) {
		gl_Position = vec4(0.0, 0.0, 0.0, 1.0);
		sphericalVertexDistance = 0.0;
		cylindricalVertexDistance = 0.0;
		vertexColor = vec4(0.0);
		texCoord0 = vec2(0.0);
		chunkVisibility = 0.0;
		return;
	}
#endif
	Section = texelFetch(Blocks, number >> 5);
#else
	int number = gl_VertexIndex >> 2;
#endif
	quad = uvec4(texelFetch(Heads, number).r, rest(number));
	uvec4 corner = cornerOf(i);
#ifdef SWAY
	sway = swayOf(0u, Section.xyz, vec3(CameraBlockPos - Section.xyz) - CameraOffset);
#endif
#if defined(FLOWERS) || defined(WATER)
	if (corner.z >> 24 == 0u) {
		corner = facing(corner, i);
	}
#endif
	// The offset comes last, so that sections agree on the corners they share. See docs/PROOF.md, lemma 28
	vec3 pos = vec3((Section.xyz - CameraBlockPos) * 2048 + place(corner) - 16384) / 2048.0 + CameraOffset;
#ifdef SWAY
	pos += swayed(sway, place(corner));
#endif
	gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);
	if (DepthOf.y != 0.0) {
		gl_Position.z = DepthOf.x * gl_Position.w + DepthOf.y;
	}
	sphericalVertexDistance = fog_spherical_distance(pos);
	cylindricalVertexDistance = fog_cylindrical_distance(pos);

	uvec3 tint = uvec3(corner.z & 0xFFu, corner.z >> 8 & 0xFFu, corner.z >> 16 & 0xFFu);
	uvec2 light = uvec2(corner.y >> 16 & 0xFFu, corner.y >> 24);
#ifdef AIR
	from = pos;
	underneath = vec2(smoothstep(168.0, 240.0, float(light.y)) * (1.0 - LampsHide * smoothstep(72.0, 216.0, float(light.x))), 0.0);
#ifdef CLOUDED
	underneath.y = cloudAbove(pos);
#endif
#ifdef MIRROR
	uint one = cornerOf(0).w;
	uint across = cornerOf(2).w;
	vec2 texel = vec2((one & 0xFFFFu) + (across & 0xFFFFu), (one >> 16) + (across >> 16)) / 131072.0;
	isWater = kindAt(texel) == 4u ? 1.0 : 0.0;
#endif
#endif
#ifdef LAMPS
	light.x = max(light.x, uint(max(lampLight(pos), 0.0) * 16.0));
#endif
#ifdef WHOLE_NUMBERS
	vertexColor = vec4(vec3(tint * (corner.z >> 24) / 255u) / 255.0, 1.0);
#ifndef OIT_ALPHA_ONLY
	vertexColor *= sample_lightmap(Sampler2, ivec2(light));
#endif
#else
	float brightness = (corner.z >> 24) / 255.0;
	vertexColor = vec4(vec3(tint) / 255.0 * brightness, 1.0);
#ifndef OIT_ALPHA_ONLY
	vertexColor *= sample_lightmap(Sampler2, vec2(light) / 255.0);
#endif
#endif
	texCoord0 = vec2(corner.w & 0xFFFFu, corner.w >> 16) / 65536.0;

	uint shown = Now - uint(Section.w);
	float visibility = shown >= Fade ? 1.0 : float(shown) / float(Fade);
#ifdef AS_ONE
	chunkVisibility = visibility;
#else
	chunkVisibility = mix(1.0, visibility, clamp((length(pos) - 16.0) / 16.0, 0.0, 1.0));
#endif
#ifdef CLEAR_AIR
	// Tells the pixels that no fog hides anything here. See docs/PROOF.md, lemma 42
	if (visibility == 1.0 && FogEnvironmentalStart < FogEnvironmentalEnd
			&& sphericalVertexDistance <= mix(FogEnvironmentalStart, FogEnvironmentalEnd, 0.9) - 1.0
			&& cylindricalVertexDistance <= FogRenderDistanceStart - 1.0) {
		vertexColor.a = 2.0;
	}
#endif
}
