#version 330
#extension GL_ARB_separate_shader_objects : require

// Colors far terrain. A face may be hundreds of blocks wide, so each pixel asks how far away it is. The fog is that of Minecraft's
// core/terrain.fsh
// PLANTS  has holes, with the edges that the texture has nearby
// CLEAR   may be water
// AIR     the light of the sky and the air change colors
// CLOUDED clouds throw shadows
// MIRROR  water shows the sky
// BORDER  only closes gaps, so each face draws all pixels it covers

#include <minecraft:fog.glsl>
#include <minecraft:globals.glsl>
#include <minecraft:oit.glsl>
#include <minecraft:projection.glsl>
#include <minecraft:terrainglobals.glsl>
#include <damascium:waves.glsl>

layout(std140) uniform Far {
	// How the player wants far terrain to look. At 100 % nothing of it changes a pixel. See docs/proof/horizon.md, 8
	vec4 Grade; // how bright, how colorful, how warm, and how many blocks away the chunks end
	vec4 Waves[3]; // of each size where the camera is in them, how many steps a block is, and how strong they are
	vec2 Water; // how much more shines through, and how much more it reflects
	float Seam;
	float Fine;
	ivec4 NearStart;
	int NearHeight;
	int IsTextured;
};

uniform sampler2D FarAtlas;
#ifdef IMPROVED_FOG
uniform sampler2D SkySampler;
#ifdef CLOUDS_IN_FOG
uniform sampler2D CloudsSampler;
uniform sampler2D CloudsDepthSampler;
#endif
#endif

layout(location = 0) in vec3 from;
layout(location = 1) in vec2 onFace;
layout(location = 2) flat in vec4 vertexColor;
layout(location = 3) flat in uvec2 pattern;
layout(location = 4) flat in vec4 area;
layout(location = 5) flat in vec4 perMean;
layout(location = 6) flat in float isWater;
#ifdef CLEAR
layout(location = 7) flat in float plane;
layout(location = 8) flat in vec4 ends;
#endif

#ifdef AIR
#include "mood.glsl"
#include "air.glsl"
#ifdef CLOUDED
#include "clouded.glsl"
#endif
#ifdef MIRROR
#include "mirror.glsl"
#endif
layout(location = 9) flat in float underneath;
#endif

#ifndef OIT_ALPHA_ONLY
layout(location = 0) out vec4 fragColor;
#endif

uint sideOf() {
	return pattern.y >> 24;
}

#ifdef AIR
// The sides are in Minecraft's order
vec3 facing() {
#ifdef PLANTS
	return vec3(0.0, 1.0, 0.0);
#else
	uint side = sideOf();
	float sign = (side & 1u) == 0u ? -1.0 : 1.0;
	return side < 2u ? vec3(0.0, sign, 0.0) : side < 4u ? vec3(0.0, 0.0, sign) : vec3(sign, 0.0, 0.0);
#endif
}

vec2 skyAt() {
#ifdef CLOUDED
	return vec2(underneath, cloudAbove(from));
#else
	return vec2(underneath, 0.0);
#endif
}
#endif

// In the atlas. Textures lie the way they do on whole blocks
vec2 onAtlas(vec2 on) {
	uint side = sideOf();
	vec2 way = vec2(side == 2u || side == 5u ? -1.0 : 1.0, side == 1u ? 1.0 : -1.0);
	return area.xy + min(fract(on * way), 0.9999) * area.zw;
}

// The color of a face is the mean of its texture. Holes have the mean as well, and so has a face without a texture
vec3 patternAt(vec2 on, vec2 right, vec2 up) {
	if ((pattern.y & 0xFFFFu) == 0u) {
		return vec3(1.0);
	}
	vec4 texel = textureGrad(FarAtlas, onAtlas(on), right * area.zw, up * area.zw) * perMean;
	return mix(vec3(1.0), texel.rgb, min(texel.a, 1.0));
}

// How dark a block is next to an edge with solid ones, from the edge to one block away: all of it up to there. See docs/proof/horizon.md, 5
vec2 darkUpTo(vec2 away) {
	vec2 near = min(away, 1.0);
	return near - 0.5 * near * near;
}

// What the blocks around a face leave of the light, where a pixel is so many blocks wide. See Edges
float shadeAt(vec2 on, vec2 pixel) {
	uint edges = pattern.y >> 16 & 0xFFu;
	if (edges == 0u) {
		return 1.0;
	}
	vec2 whole = vec2(pattern.x & 0xFFFFu, pattern.x >> 16);
	vec2 low = clamp(on - 0.5 * pixel, vec2(0.0), whole - 1e-3);
	vec2 high = clamp(on + 0.5 * pixel, low + 1e-3, whole);
	vec2 first = (darkUpTo(high) - darkUpTo(low)) / (high - low);
	vec2 last = (darkUpTo(whole - low) - darkUpTo(whole - high)) / (high - low);
	vec4 sides = vec4(edges & 1u, edges >> 1 & 1u, edges >> 2 & 1u, edges >> 3 & 1u);
	vec4 corners = vec4(edges >> 4 & 1u, edges >> 5 & 1u, edges >> 6 & 1u, edges >> 7 & 1u);
	vec4 atCorners = vec4(first.x, last.x, first.x, last.x) * vec4(first.yy, last.yy);
	return 1.0 - 0.4 * dot(sides, vec4(first.x, last.x, first.y, last.y)) - 0.2 * dot(corners - sides.xyxy - sides.zzww, atCorners);
}

// From 0 where the chunks end to 1 some way behind, so that there is no edge
float farness() {
	return smoothstep(Grade.w, Grade.w + 128.0, length(from.xz));
}

vec3 graded(vec3 color) {
	if (Grade.xyz == vec3(1.0, 1.0, 0.0)) {
		return color;
	}
	vec3 gray = vec3(dot(color, vec3(0.299, 0.587, 0.114)));
	vec3 warmth = vec3(1.0 + Grade.z, 1.0, 1.0 - Grade.z);
	return mix(color, max(mix(gray, color, Grade.y), 0.0) * Grade.x * warmth, farness());
}

#ifdef CLEAR
// The place in the plane of the face that is seen in the middle of a pixel, whatever the graphics card has made of the face. See
// docs/proof/horizon.md, lemma 4
vec3 onPlane(vec3 place, uint side) {
	return side < 2u ? place.xzy : side < 4u ? place : place.zyx;
}

vec2 seenAt(vec2 pixel) {
	uint side = sideOf();
	vec2 at = pixel / ScreenSize * 2.0 - 1.0;
	mat4 rows = transpose(ProjMat * ModelViewMat);
	// All that is seen in this column and in this row of pixels: two lines in the plane, which cross each other
	vec4 column = rows[0] - at.x * rows[3];
	vec4 row = rows[1] - at.y * rows[3];
	vec3 first = onPlane(column.xyz, side);
	vec3 second = onPlane(row.xyz, side);
	vec3 on = cross(vec3(first.xy, first.z * plane + column.w), vec3(second.xy, second.z * plane + row.w));
	return on.xy / on.z;
}

float cleared(float alpha) {
	if (Water.x == 1.0) {
		return alpha;
	}
	float through = 1.0 - alpha;
	float more = through * Water.x;
	more = Water.x > 1.0 ? max(through, min(more, 0.9)) : more;
	return 1.0 - mix(through, more, farness());
}

float wave(vec4 one, vec2 along, float pixel) {
	return one.w * (1.0 - smoothstep(0.2, 0.5, pixel * one.z)) * dot(damascium_gradient(from.xz * one.z + one.xy), along);
}

// By how much the waves make water brighter, where a pixel is so many blocks wide
float waves(float pixel) {
	if (Waves[0].w == 0.0) {
		return 1.0;
	}
	// As in FarLook, where they go
	float light = wave(Waves[0], vec2(0.8, 0.6), pixel) + wave(Waves[1], vec2(0.28, 0.96), pixel)
		+ wave(Waves[2], vec2(0.96, -0.28), pixel);
	return 1.0 + light * farness();
}
#endif

#ifndef OIT_ALPHA_ONLY
vec3 behindFog() {
	#ifdef IMPROVED_FOG
	ivec2 pixel = ivec2(gl_FragCoord.xy);
	vec3 sky = texelFetch(SkySampler, pixel, 0).rgb;
	#ifdef CLOUDS_IN_FOG
	vec4 clouds = texelFetch(CloudsSampler, pixel, 0);
	float areBehind = step(texelFetch(CloudsDepthSampler, pixel, 0).r, gl_FragCoord.z);
	return mix(sky, clouds.rgb / (clouds.a > 0.0 ? clouds.a : 1.0), clouds.a * areBehind);
	#else
	return sky;
	#endif
	#else
	return FogColor.rgb;
	#endif
}

vec3 fogged(vec3 color) {
	float haze = linear_fog_value(fog_spherical_distance(from), FogEnvironmentalStart, FogEnvironmentalEnd);
	float end = linear_fog_value(fog_cylindrical_distance(from), FogRenderDistanceStart, FogRenderDistanceEnd);
	float background = max(smoothstep(0.9, 1.0, haze), end);
	vec3 target = background > 0.0 ? mix(FogColor.rgb, behindFog(), background) : FogColor.rgb;
	return mix(color, target, max(haze, end));
}
#endif

void main() {
#ifdef CLEAR
	vec2 on = seenAt(gl_FragCoord.xy);
#ifndef BORDER
	if (any(lessThan(on, ends.xy)) || any(greaterThanEqual(on, ends.zw))) {
		discard;
	}
#endif
	// Most of these faces are smaller than a pixel. There the graphics card does not know well what the next pixel would see
	vec2 right = seenAt(gl_FragCoord.xy + vec2(1.0, 0.0)) - on;
	vec2 up = seenAt(gl_FragCoord.xy + vec2(0.0, 1.0)) - on;
	on -= ends.xy;
#else
	vec2 on = onFace;
	vec2 right = dFdx(onFace);
	vec2 up = dFdy(onFace);
#endif
	vec4 color = vertexColor;
#ifdef PLANTS
	// Its pixels have the size that they have nearby, because the edges of a blade depend on it
	vec4 blade = textureLod(FarAtlas, onAtlas(on), 0.0);
	if (blade.a < 0.1) {
		discard;
	}
	color.rgb *= blade.rgb * perMean.rgb;
#else
	color.rgb *= patternAt(on, right, up);
#ifndef CLEAR
	color.rgb *= shadeAt(on, abs(right) + abs(up));
#endif
#endif
	color.rgb = graded(color.rgb);
#ifdef AIR
	color.rgb = underSky(color.rgb, facing(), skyAt());
#endif
#ifdef CLEAR
	if (isWater > 0.5) {
		float pixel = max(length(right), length(up));
#ifdef MIRROR
		if (Mirror == 0.0) {
			color.rgb *= waves(pixel);
			color.a = cleared(color.a);
		}
		color = mirrored(color, from, facing(), underneath, pixel, FogColor.rgb);
#else
		color.rgb *= waves(pixel);
		color.a = cleared(color.a);
#endif
	}
#endif
#ifdef AIR
	color.rgb = throughAir(color.rgb, from, FogColor.rgb);
#endif
#ifdef OIT_ALPHA_ONLY
	executeAlphaOnlyPhase(gl_FragCoord.z, color.a);
#else
	fragColor = vec4(fogged(color.rgb), color.a);
	#ifdef OIT_ACCUMULATE
	fragColor = sampleColorForAccumulation(fragColor);
	#endif
#endif
}
