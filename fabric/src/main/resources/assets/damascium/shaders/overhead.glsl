// What the sky gets on top of what Minecraft draws: the shine around the sun, and the picture of night.fsh. Asks for mood.glsl
#include "nightabove.glsl"

vec3 lightAbove(vec3 towards, vec2 pixel) {
	float sun = max(dot(towards, SunAt), 0.0);
	sun *= sun;
	sun *= sun;
	vec3 light = Shine * sun * sun;
	if (Dark > 0.0 && towards.y > 0.0) {
		light += nightAbove(towards);
	}
	// A bit of noise, or the soft edges would show steps
	float noise = fract(52.9829189 * fract(dot(pixel, vec2(0.06711056, 0.00583715))));
	return light + (noise - 0.5) / 255.0;
}
