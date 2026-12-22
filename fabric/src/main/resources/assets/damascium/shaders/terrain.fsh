#ifndef ALPHA_TEST
layout(early_fragment_tests) in;
#endif

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

in float vertexDistance;
in vec4 vertexColor;
in vec2 texCoord0;

out vec4 fragColor;

void main() {
	vec4 color = texture(Sampler0, texCoord0) * vertexColor * ColorModulator;
#ifdef ALPHA_TEST
	if (color.a < ALPHA_TEST) {
		discard;
	}
#endif
	if (vertexDistance > FogStart) {
		float fog = vertexDistance < FogEnd ? smoothstep(FogStart, FogEnd, vertexDistance) : 1.0;
		color.rgb = mix(color.rgb, FogColor.rgb, fog * FogColor.a);
	}
	fragColor = color;
}
