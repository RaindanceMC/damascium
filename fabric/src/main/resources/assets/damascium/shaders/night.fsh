// Paints a quarter of the northern lights
uniform int Turn;      // counts pictures
uniform float Seconds;
uniform float Day;     // stays the same for a night
uniform float Aurora;  // how strong they are
#include "aurora.glsl"

in vec2 at;

out vec4 color;

void main() {
	vec3 light;
	if (!isPainted(at, gl_FragCoord.xy, Turn, Day, Seconds, light)) {
		discard;
	}
	color = vec4(light * Aurora, 0.12);
}
