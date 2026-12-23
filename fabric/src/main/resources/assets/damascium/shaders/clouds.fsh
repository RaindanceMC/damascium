#ifndef OLD
layout(early_fragment_tests) in;
#endif

uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

in float vertexDistance;
in vec4 vertexColor;

out vec4 fragColor;

void main() {
	vec4 color = vertexColor * ColorModulator;
	if (vertexDistance > FogStart) {
		float fog = vertexDistance < FogEnd ? smoothstep(FogStart, FogEnd, vertexDistance) : 1.0;
		color.rgb = mix(color.rgb, FogColor.rgb, fog * FogColor.a);
	}
	fragColor = color;
}
