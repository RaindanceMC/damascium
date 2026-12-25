// Colors the terrain. The switches are those of terrain.vsh, and
// ALPHA_TEST  how opaque a pixel has to be
// HULLS       leaves out the water inside of ships
#if !defined(ALPHA_TEST) && !defined(HULLS) && !defined(OLD)
layout(early_fragment_tests) in;
#endif

uniform sampler2D Sampler0;
#include "fog.glsl"
#ifdef AIR
#include "air.glsl"
in vec3 from;
in vec2 underneath;
#ifdef MIRROR
#include "waves.glsl"
#include "mirror.glsl"
uniform vec2 WaterTexel; // the middle of the texture of still water
flat in float isWater;
#endif
#endif
#ifdef HULLS
uniform sampler2D HullBegin;
uniform sampler2D HullEnd;
#endif

#ifdef OLD
// Until GLSL 4.20 both sides have to say it
#ifdef CLEAR
invariant in vec3 vertexColor;
#else
invariant in float vertexDistance;
invariant in vec4 vertexColor;
#endif
invariant in vec2 texCoord0;
#else
#ifdef CLEAR
in vec3 vertexColor;
#else
in float vertexDistance;
in vec4 vertexColor;
#endif
in vec2 texCoord0;
#endif

out vec4 fragColor;

void main() {
#ifdef HULLS
	ivec2 pixel = ivec2(gl_FragCoord.xy);
	if (gl_FragCoord.z > texelFetch(HullBegin, pixel, 0).r && gl_FragCoord.z < texelFetch(HullEnd, pixel, 0).r) {
		discard;
	}
#endif
#ifdef CLEAR
	vec4 color = texture(Sampler0, texCoord0) * vec4(vertexColor, 1.0);
#else
	vec4 color = texture(Sampler0, texCoord0) * vertexColor;
#endif
#ifdef MIRROR
	if (isWater > 0.5 && Mirror > 0.0) {
		// Its mean color: what a texture shows of waves would stand still in the reflection
		color = textureLod(Sampler0, WaterTexel, 4.0) * vertexColor;
	}
#endif
#ifdef ALPHA_TEST
	if (color.a < ALPHA_TEST) {
		discard;
	}
#endif
#ifdef AIR
	vec3 right = dFdx(from);
	vec3 up = dFdy(from);
	vec3 normal = normalize(cross(right, up));
	color.rgb = underSky(color.rgb, normal, underneath);
#ifdef MIRROR
	if (isWater > 0.5) {
		color = mirrored(color, from, normal, underneath.x, max(length(right), length(up)), FogColor.rgb);
	}
#endif
	color.rgb = throughAir(color.rgb, from, FogColor.rgb);
#endif
#ifdef CLEAR
	fragColor = color;
#else
	fragColor = vec4(fogged(color.rgb, vertexDistance), color.a);
#endif
}
