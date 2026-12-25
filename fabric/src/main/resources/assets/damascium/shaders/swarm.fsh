// Colors one of the small things that SwarmPainter draws
#include "fog.glsl"

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;

in vec2 texCoord0;
in float vertexDistance;
flat in vec4 vertexColor;

out vec4 fragColor;

void main() {
	vec4 color = texture(Sampler0, texCoord0) * vertexColor * ColorModulator;
	if (color.a < 0.02) {
		discard;
	}
	fragColor = vec4(fogged(color.rgb, vertexDistance), color.a);
}
