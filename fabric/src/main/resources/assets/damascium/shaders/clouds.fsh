// Colors one face of a cloud
#ifndef OLD
layout(early_fragment_tests) in;
#endif

uniform vec4 ColorModulator;
#include "fog.glsl"

in float vertexDistance;
in vec4 vertexColor;

out vec4 fragColor;

void main() {
	vec4 color = vertexColor * ColorModulator;
	fragColor = vec4(fogged(color.rgb, vertexDistance), color.a);
}
