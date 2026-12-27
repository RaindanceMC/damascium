// Colors far terrain without a shader pack. A face may be hundreds of blocks wide, so each pixel asks how far away it is
// PLANTS  has holes, with the edges that the texture has nearby
// CLEAR   may be water
#if !defined(PLANTS) && !defined(CLEAR)
layout(early_fragment_tests) in;
#endif

uniform sampler2D Sampler0;
uniform int FogShape;
uniform vec4 ColorModulator;
// Where the fog in front of the end of far terrain starts and ends
uniform vec2 Edge;
#include "fog.glsl"
#include "look.glsl"
#include "edges.glsl"
#include "pattern.glsl"
#ifdef AIR
#include "mood.glsl"
#include "air.glsl"
#ifdef CLOUDED
#include "clouded.glsl"
#endif
#ifdef MIRROR
#include "mirror.glsl"
#endif
flat in float underneath;

// The sides are in Minecraft's order, and everything else grows upwards
vec3 facing(uint side) {
	if (side > 5u) {
		return vec3(0.0, 1.0, 0.0);
	}
	float sign = (side & 1u) == 0u ? -1.0 : 1.0;
	return side < 2u ? vec3(0.0, sign, 0.0) : side < 4u ? vec3(0.0, 0.0, sign) : vec3(sign, 0.0, 0.0);
}
#endif

in vec3 from;
flat in vec4 vertexColor;
flat in uvec2 pattern;
flat in float isWater;
#ifdef CLEAR
#include "far.glsl"
uniform mat4 ViewProjection;
uniform vec2 ScreenSize;
uniform bool IsBorder; // only closes gaps
flat in float plane;
flat in vec2 low;
flat in vec2 high;

// Where in the plane of the face the middle of a pixel lies, whatever the graphics card has made of the face. See docs/proof/horizon.md,
// lemma 4
vec2 seenAt(vec2 pixel) {
	uint side = pattern.y >> 24;
	vec2 at = pixel / ScreenSize * 2.0 - 1.0;
	mat4 rows = transpose(ViewProjection);
	// All that is seen in this column and in this row of pixels: two lines in the plane, which cross each other
	vec4 column = rows[0] - at.x * rows[3];
	vec4 row = rows[1] - at.y * rows[3];
	vec3 first = farOnPlane(column.xyz, side);
	vec3 second = farOnPlane(row.xyz, side);
	vec3 on = cross(vec3(first.xy, first.z * plane + column.w), vec3(second.xy, second.z * plane + row.w));
	return on.xy / on.z;
}
#else
in vec2 onFace;
#endif

out vec4 fragColor;

void main() {
#ifdef CLEAR
	vec2 on = seenAt(gl_FragCoord.xy);
	if (!IsBorder && (any(lessThan(on, low)) || any(greaterThanEqual(on, high)))) {
		discard;
	}
	// Most of these faces are smaller than a pixel. There the graphics card does not know well what the next pixel would see
	vec2 right = seenAt(gl_FragCoord.xy + vec2(1.0, 0.0)) - on;
	vec2 up = seenAt(gl_FragCoord.xy + vec2(0.0, 1.0)) - on;
	vec2 onFace = on - low;
#elif !defined(PLANTS)
	vec2 right = dFdx(onFace);
	vec2 up = dFdy(onFace);
#endif
	vec4 color = vertexColor * ColorModulator;
#ifdef PLANTS
	vec4 blade = farBlade(Sampler0, onFace, pattern);
	if (blade.a < 0.1) {
		discard;
	}
	color.rgb *= blade.rgb;
#else
	color.rgb *= farPattern(Sampler0, onFace, right, up, pattern);
#ifndef CLEAR
	color.rgb *= farShade(onFace, abs(right) + abs(up), pattern);
#endif
#endif
	color.rgb = damascium_graded(color.rgb, from);
#ifdef AIR
#ifdef PLANTS
	vec3 normal = vec3(0.0, 1.0, 0.0);
#else
	vec3 normal = facing(pattern.y >> 24);
#endif
#ifdef CLOUDED
	color.rgb = underSky(color.rgb, normal, vec2(underneath, cloudAbove(from)));
#else
	color.rgb = underSky(color.rgb, normal, vec2(underneath, 0.0));
#endif
#endif
#ifdef CLEAR
	if (isWater > 0.5) {
		float pixel = max(length(right), length(up));
#ifdef MIRROR
		if (Mirror == 0.0) {
			color.rgb *= damascium_waves(from, pixel, damascium_farness(from));
			color.a = damascium_cleared(color.a, from);
		}
		color = mirrored(color, from, normal, underneath, pixel, FogColor.rgb);
#else
		color.rgb *= damascium_waves(from, pixel, damascium_farness(from));
		color.a = damascium_cleared(color.a, from);
#endif
	}
#endif
#ifdef AIR
	color.rgb = throughAir(color.rgb, from, FogColor.rgb);
#endif
	float away = FogShape == 0 ? length(from) : max(length(from.xz), abs(from.y));
	fragColor = vec4(mix(fogged(color.rgb, away), FogColor.rgb, smoothstep(Edge.x, Edge.y, away) * FogColor.a), color.a);
}
