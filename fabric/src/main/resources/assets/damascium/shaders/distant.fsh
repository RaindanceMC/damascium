// Colors far terrain without a shader pack. A face may be hundreds of blocks wide, so each pixel asks how far away it is
layout(early_fragment_tests) in;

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
	vec2 right = dFdx(onTexture) * area.zw;
	vec2 up = dFdy(onTexture) * area.zw;
	if (area.z > 0.0) {
		// The color is the mean of the texture already. Holes have it, too
		vec4 texel = textureGrad(Sampler0, area.xy + min(fract(onTexture), 0.9999) * area.zw, right, up) * perMean;
		color.rgb *= mix(vec3(1.0), texel.rgb, min(texel.a, 1.0));
	}
	float away = FogShape == 0 ? length(from) : max(length(from.xz), abs(from.y));
	fragColor = vec4(fogged(color.rgb, away), color.a);
}
