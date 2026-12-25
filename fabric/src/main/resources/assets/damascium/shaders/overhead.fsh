// What the sky gets on top of what Minecraft draws: the shine around the sun, and the picture of night.fsh
uniform vec3 SunAt;
uniform vec3 Shine;
#include "nightabove.glsl"

in vec3 direction;

out vec4 color;

void main() {
	vec3 towards = normalize(direction);
	float sun = max(dot(towards, SunAt), 0.0);
	sun *= sun;
	sun *= sun;
	vec3 light = Shine * sun * sun;
	if (Dark > 0.0 && towards.y > 0.0) {
		light += nightAbove(towards);
	}
	// A bit of noise, or the soft edges would show steps
	float noise = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
	color = vec4(light + (noise - 0.5) / 255.0, 0.0);
}
