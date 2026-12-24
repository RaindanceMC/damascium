// Colors far terrain without a shader pack. A face may be hundreds of blocks wide, so each pixel asks how far away it is
// PLANTS  has holes, with the edges that the texture has nearby
#ifndef PLANTS
layout(early_fragment_tests) in;
#endif

uniform sampler2D Sampler0;
uniform int FogShape;
uniform vec4 ColorModulator;
#include "fog.glsl"

in vec3 from;
in vec2 onTexture;
flat in vec4 vertexColor;
flat in vec4 area;
flat in vec4 perMean;

out vec4 fragColor;

void main() {
	vec4 color = vertexColor * ColorModulator;
	vec2 place = area.xy + min(fract(onTexture), 0.9999) * area.zw;
#ifdef PLANTS
	vec4 texel = textureLod(Sampler0, place, 0.0);
	if (texel.a < 0.1) {
		discard;
	}
	color.rgb *= texel.rgb * perMean.rgb;
#else
	vec2 right = dFdx(onTexture) * area.zw;
	vec2 up = dFdy(onTexture) * area.zw;
	if (area.z > 0.0) {
		// The color is the mean of the texture already. Holes have it, too
		vec4 texel = textureGrad(Sampler0, place, right, up) * perMean;
		color.rgb *= mix(vec3(1.0), texel.rgb, min(texel.a, 1.0));
	}
#endif
	float away = FogShape == 0 ? length(from) : max(length(from.xz), abs(from.y));
	fragColor = vec4(fogged(color.rgb, away), color.a);
}
