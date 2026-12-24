// Colors one streak of rain or snow
#include "fog.glsl"

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;

in vec2 texCoord0;
in vec2 place;
flat in vec4 vertexColor;
flat in vec4 distances;

out vec4 fragColor;

void main() {
	vec4 color = texture(Sampler0, texCoord0) * vertexColor * ColorModulator;
	if (color.a < 0.1) {
		discard;
	}
	// As Minecraft has it: straight between the corners of either triangle of the curtain
	float vertexDistance = place.x >= place.y ? distances.x + place.x * (distances.y - distances.x) + place.y * (distances.z - distances.y)
		: distances.x + place.y * (distances.w - distances.x) + place.x * (distances.z - distances.w);
	fragColor = vec4(fogged(color.rgb, vertexDistance), color.a);
}
