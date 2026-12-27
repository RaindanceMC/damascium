// Livelier colors, and the light around what shines
uniform sampler2D Picture;
uniform sampler2D Light;
uniform vec2 Pixel;
uniform float Bloom;
uniform float Vividness;
#include "grading.glsl"

out vec4 color;

void main() {
	vec4 from = texelFetch(Picture, ivec2(gl_FragCoord.xy), 0);
	vec3 seen = from.rgb;
	if (Bloom > 0.0) {
		seen = bloomed(seen, texture(Light, gl_FragCoord.xy * Pixel).rgb, Bloom);
	}
	if (Vividness > 0.0) {
		seen = vivid(seen, Vividness);
	}
	color = vec4(min(seen, 1.0), from.a);
}
