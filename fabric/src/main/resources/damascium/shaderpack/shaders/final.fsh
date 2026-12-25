#version 330 compatibility
#include "/lib/common.glsl"
#include "/lib/targets.glsl"
#include "/lib/space.glsl"
#include "/lib/sky.glsl"
#include "/lib/water.glsl"

const bool colortex3MipmapEnabled = true;

uniform sampler2D colortex3;
uniform sampler2D colortex5;
uniform float viewWidth;
uniform float viewHeight;
uniform int isEyeInWater;
uniform ivec2 eyeBrightnessSmooth;
uniform float blindness;
uniform float darknessFactor;

in vec2 uv;

layout(location = 0) out vec4 color;

// Smooth between the large pixels of a smaller picture
vec3 softLook(float level) {
	vec2 size = vec2(textureSize(colortex3, int(level)));
	vec2 at = uv * size + 0.5;
	vec2 f = fract(at);
	at = (floor(at) + f * f * (3.0 - 2.0 * f) - 0.5) / size;
	return textureLod(colortex3, at, level).rgb;
}

vec3 bloom() {
	return (softLook(2.0) * 0.26 + softLook(3.0) * 0.24 + softLook(4.0) * 0.20 + softLook(5.0) * 0.17 + softLook(6.0) * 0.13);
}

vec3 aroundEye(vec3 light, float away, vec3 direction) {
	if (isEyeInWater == 1) {
		float open = float(eyeBrightnessSmooth.y) / 240.0;
		// Brighter where the light comes from
		float towards = 0.35 + 0.95 * square(direction.y * 0.5 + 0.5) * 2.0;
		vec3 water = WATER_COLOR * (sunLight() * 0.4 + skyLight() * 0.9) * (0.10 + 0.90 * open) + vec3(0.0004, 0.0012, 0.0016);
		vec3 left = exp(-WATER_LOST * vec3(0.20, 0.17, 0.155) * away);
		light = light * left + water * 1.5 * towards * (1.0 - left);
	} else if (isEyeInWater == 2) {
		light = mix(vec3(1.3, 0.24, 0.02), light, exp(-away * 1.6));
	} else if (isEyeInWater == 3) {
		light = mix(skyLight() * 0.8, light, exp(-away * 1.2));
	}
	float dark = max(blindness, darknessFactor);
	return dark > 0.0 ? light * mix(1.0, exp(-away * 0.35), dark) : light;
}

// From light to what a screen can show. Straight in the middle, bright parts slowly turn white
vec3 toScreen(vec3 light) {
	light *= 1.0 * BRIGHTNESS / 100.0;
	float before = luminance(light);
	const float WHITE = 6.5;
	vec3 each = light * (1.0 + light / (WHITE * WHITE)) / (1.0 + light);
	float together = before * (1.0 + before / (WHITE * WHITE)) / (1.0 + before);
	// Color by color it loses its tone, all at once it stays too strong
	vec3 shown = mix(light * together / max(before, 1e-4), each, 0.62);
	shown = toColor(saturate(shown));
	// A bit more contrast
	shown = mix(shown, shown * shown * (3.0 - 2.0 * shown), 0.52);
	float grey = luminance(shown);
	return mix(vec3(grey), shown, 1.05 * SATURATION / 100.0);
}

void main() {
	ivec2 at = ivec2(gl_FragCoord.xy);
	ivec2 last = ivec2(viewWidth, viewHeight) - 1;
	vec3 light = texelFetch(colortex3, at, 0).rgb;
#if SHARPNESS > 0
	vec3 a = texelFetch(colortex3, min(at + ivec2(1, 0), last), 0).rgb;
	vec3 b = texelFetch(colortex3, max(at - ivec2(1, 0), ivec2(0)), 0).rgb;
	vec3 c = texelFetch(colortex3, min(at + ivec2(0, 1), last), 0).rgb;
	vec3 d = texelFetch(colortex3, max(at - ivec2(0, 1), ivec2(0)), 0).rgb;
	vec3 lowest = min(light, min(min(a, b), min(c, d)));
	vec3 highest = max(light, max(max(a, b), max(c, d)));
	light = clamp(light + (light * 4.0 - a - b - c - d) * 0.16 * SHARPNESS / 100.0, lowest, highest);
#endif
	if (isEyeInWater > 0 || blindness > 0.0 || darknessFactor > 0.0) {
		vec3 view;
		int seen = seenAt(uv, depthtex0, 1.0, view);
		light = aroundEye(light, seen == NOTHING ? 400.0 : length(view), normalize(toScene(view)));
	}
#if LIGHT_SHAFTS > 0
	light += textureLod(colortex5, uv, 0.0).rgb;
#endif
#if BLOOM > 0
	light = mix(light, bloom(), 0.075 * BLOOM / 100.0 * (isEyeInWater == 1 ? 2.5 : 1.0));
#endif
	vec3 shown = toScreen(light);
	// Hides the steps between 8 bits
	color = vec4(shown + (ditherAt(gl_FragCoord.xy) - 0.5) / 255.0, 1.0);
}
