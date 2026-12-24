// Colors the terrain. The switches are those of terrain.vsh, and
// ALPHA_TEST  how opaque a pixel has to be
// HULLS       leaves out the water inside of ships
#if !defined(ALPHA_TEST) && !defined(HULLS) && !defined(OLD)
layout(early_fragment_tests) in;
#endif

uniform sampler2D Sampler0;
#include "fog.glsl"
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
#ifdef ALPHA_TEST
	if (color.a < ALPHA_TEST) {
		discard;
	}
#endif
#ifdef CLEAR
	fragColor = color;
#else
	fragColor = vec4(fogged(color.rgb, vertexDistance), color.a);
#endif
}
