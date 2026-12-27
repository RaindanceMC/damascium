#include "mood.glsl"
#include "overhead.glsl"

in vec3 direction;

out vec4 color;

void main() {
	color = vec4(lightAbove(normalize(direction), gl_FragCoord.xy), 0.0);
}
