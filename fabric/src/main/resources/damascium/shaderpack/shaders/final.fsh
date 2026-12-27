#version 330 compatibility
#include "/lib/common.glsl"
#include "/lib/targets.glsl"
#include "/lib/space.glsl"
#include "/lib/sky.glsl"
#include "/lib/water.glsl"
#include "/lib/soft.glsl"

uniform sampler2D colortex3;
uniform sampler2D colortex5;
uniform sampler2D colortex11;
uniform float viewWidth;
uniform float viewHeight;
uniform int isEyeInWater;
uniform ivec2 eyeBrightnessSmooth;
uniform float blindness;
uniform int frameCounter;
uniform float darknessFactor;
uniform float frameTimeCounter;
uniform float rainStrength;
uniform float centerDepthSmooth;
uniform mat4 gbufferProjection;
uniform mat4 gbufferPreviousProjection;
uniform mat4 gbufferPreviousModelView;
uniform vec3 cameraPosition;
uniform vec3 previousCameraPosition;
uniform vec3 sunPosition;
uniform bool hasCeiling;

#include "/lib/camera.glsl"

in vec2 uv;

layout(location = 0) out vec4 color;

#ifdef QUICK_EDGES
float glare(vec2 at) {
	float light = luminance(textureLod(colortex3, at, 0.0).rgb);
	return light / (1.0 + light);
}

// Blurs along edges, which it finds by comparing the corners around a pixel (after Lottes 2009, FXAA)
vec3 alongEdges(vec2 at, vec2 size, vec3 light) {
	vec2 pixel = 1.0 / size;
	float here = luminance(light) / (1.0 + luminance(light));
	float a = glare(at + vec2(-0.5, -0.5) * pixel);
	float b = glare(at + vec2(0.5, -0.5) * pixel);
	float c = glare(at + vec2(-0.5, 0.5) * pixel);
	float d = glare(at + vec2(0.5, 0.5) * pixel);
	float lowest = min(here, min(min(a, b), min(c, d)));
	float highest = max(here, max(max(a, b), max(c, d)));
	if (highest - lowest < max(0.02, highest * 0.10)) {
		return light;
	}
	vec2 way = vec2(c + d - a - b, a + c - b - d);
	way = clamp(way / (min(abs(way.x), abs(way.y)) + 0.03 * (a + b + c + d) + 1e-3), -6.0, 6.0) * pixel;
	vec3 close = 0.5 * (textureLod(colortex3, at - way / 6.0, 0.0).rgb + textureLod(colortex3, at + way / 6.0, 0.0).rgb);
	vec3 wide = 0.5 * close + 0.25 * (textureLod(colortex3, at - way / 2.0, 0.0).rgb + textureLod(colortex3, at + way / 2.0, 0.0).rgb);
	float light2 = luminance(wide) / (1.0 + luminance(wide));
	return light2 < lowest || light2 > highest ? close : wide;
}
#endif

vec3 throughWater(vec3 light, float away, vec3 direction) {
	float open = float(eyeBrightnessSmooth.y) / 240.0;
	// Brighter where the light comes from
	float towards = 0.35 + 0.95 * square(direction.y * 0.5 + 0.5) * 2.0;
	vec3 water = WATER_COLOR * (sunLight() * 0.4 + skyLight() * 0.9) * (0.10 + 0.90 * open) + vec3(0.0004, 0.0012, 0.0016);
	vec3 left = exp(-WATER_LOST * vec3(0.20, 0.17, 0.155) * (100.0 / DIVING_CLARITY) * away);
	return light * left + water * 1.5 * towards * (1.0 - left);
}

// Lava, snow, and eyes that hardly see. Whoever is blind sees 5 blocks far in Minecraft, and 15 in darkness. Nobody may see more here
vec3 throughDark(vec3 light, float away) {
	if (isEyeInWater == 2) {
		light = mix(vec3(1.3, 0.24, 0.02), light, exp(-away * 1.6));
	} else if (isEyeInWater == 3) {
		light = mix(skyLight() * 0.8, light, exp(-away * 1.2));
	}
	float blind = 5.0 / max(blindness, 1e-3);
	float dark = 15.0 / max(darknessFactor, 1e-3);
	return light * square(saturate((blind - away) / (0.75 * blind)) * saturate((dark - away) / (0.25 * dark)));
}

// From light to what a screen can show. Straight in the middle, bright parts slowly turn white. lib/common.glsl has the way back
vec3 developed(vec3 light) {
	// Eyes see no colors in the dark, and what is left of them turns blue
	float dim = exp(-luminance(light) * 90.0) * NIGHT_VISION / 100.0;
	light = mix(light, luminance(light) * vec3(0.60, 0.92, 1.80), 0.35 * dim);
	light *= vec3(RED, GREEN, BLUE) / 100.0 * BRIGHTNESS / 100.0;
	float before = luminance(light);
	vec3 each = light * (1.0 + light / (WHITE * WHITE)) / (1.0 + light);
	float together = before * (1.0 + before / (WHITE * WHITE)) / (1.0 + before);
	// Color by color it loses its tone, all at once it stays too strong
	vec3 shown = mix(light * together / max(before, 1e-4), each, 0.62);
	shown = toColor(saturate(shown));
	// A bit more contrast
	shown = mix(shown, shown * shown * (3.0 - 2.0 * shown), 0.12 * CONTRAST / 100.0);
	float grey = luminance(shown);
	// Pale colors gain more than those that are strong already
	float strong = max(shown.r, max(shown.g, shown.b)) - min(shown.r, min(shown.g, shown.b));
	float more = 1.0 + (VIBRANCE - 100.0) / 100.0 * 0.6 * square(1.0 - strong);
	return mix(vec3(grey), shown, 1.05 * SATURATION / 100.0 * more);
}

void main() {
	// The picture has as many pixels as the window by now, its depth may have fewer
	vec2 size = vec2(textureSize(colortex3, 0));
	vec2 place = uv;
#if DIVING_SWAY > 0
	if (isEyeInWater == 1) {
		place += sin(frameTimeCounter * vec2(1.1, 1.4) + uv.yx * vec2(13.0, 11.0)) * 0.0022 * DIVING_SWAY / 100.0;
	}
#endif
#if HEAT_HAZE > 0
	if (hasCeiling && isEyeInWater == 0) {
		float hot = smoothstep(6.0, 70.0, awayAt(uv));
		place += sin(frameTimeCounter * vec2(3.1, 4.7) + uv.yx * vec2(90.0, 60.0)) * vec2(0.0005, 0.0009) * hot * HEAT_HAZE / 100.0;
	}
#endif
	ivec2 last = ivec2(size) - 1;
	ivec2 at = clamp(ivec2(place * size), ivec2(0), last);
	vec3 light = texelFetch(colortex3, at, 0).rgb;
#ifdef QUICK_EDGES
	light = alongEdges(place, size, light);
#endif
#if COLOR_FRINGES > 0
	vec2 fringe = (uv - 0.5) * dot(uv - 0.5, uv - 0.5) * 0.020 * COLOR_FRINGES / 100.0;
	light.r = textureLod(colortex3, place - fringe, 0.0).r;
	light.b = textureLod(colortex3, place + fringe, 0.0).b;
#endif
#if SHARPNESS > 0
	vec3 a = texelFetch(colortex3, min(at + ivec2(1, 0), last), 0).rgb;
	vec3 b = texelFetch(colortex3, max(at - ivec2(1, 0), ivec2(0)), 0).rgb;
	vec3 c = texelFetch(colortex3, min(at + ivec2(0, 1), last), 0).rgb;
	vec3 d = texelFetch(colortex3, max(at - ivec2(0, 1), ivec2(0)), 0).rgb;
	vec3 lowest = min(light, min(min(a, b), min(c, d)));
	vec3 highest = max(light, max(max(a, b), max(c, d)));
	light = clamp(light + (light * 4.0 - a - b - c - d) * 0.16 * SHARPNESS / 100.0, lowest, highest);
#endif
#if MOTION_BLUR > 0 || DEPTH_OF_FIELD > 0 || FAR_BLUR > 0
	// The hand is always sharp
	if (textureLod(depthtex0, place, 0.0).r > 0.56) {
		vec3 view;
		int seen = seenAt(place, depthtex0, 1.0, view);
#if MOTION_BLUR > 0
		light = blurredByMotion(place, seen == NOTHING ? view * 1e3 : view, ditherAt(gl_FragCoord.xy));
#endif
#if DEPTH_OF_FIELD > 0 || FAR_BLUR > 0
		float focus = max(-toView(vec2(0.5), centerDepthSmooth, gbufferProjectionInverse).z, 0.5);
		light = blurredByLens(place, seen == NOTHING ? 1e4 : -view.z, focus, ditherAt(gl_FragCoord.xy, frameCounter));
#endif
	}
#endif
	bool isDark = isEyeInWater > 1 || blindness > 0.0 || darknessFactor > 0.0;
	vec3 view = vec3(0.0);
	float away = 0.0;
	if (isEyeInWater == 1 || isDark) {
		away = seenAt(uv, depthtex0, 1.0, view) == NOTHING ? 400.0 : length(view);
	}
	if (isEyeInWater == 1) {
		light = throughWater(light, away, normalize(toScene(view)));
	}
#if LIGHT_SHAFTS > 0 || NETHER_STORM > 0 || LIGHT_FOG > 0
	// In front of the sky a shadow takes away light, with strong beams more than there is
	light = max(light + textureLod(colortex5, uv, 0.0).rgb, 0.0);
#endif
#if BLOOM > 0
	light = mix(light, softLook(colortex11, uv, 0.0), 0.075 * BLOOM / 100.0 * (isEyeInWater == 1 ? 2.5 : 1.0));
#endif
#if LENS_FLARE > 0
	light += isEyeInWater == 0 ? flare(uv) : vec3(0.0);
#endif
	// Last, or the glow of what cannot be seen would tell where it is
	light = isDark ? throughDark(light, away) : light;
#if ADAPTATION > 0
	light *= 1.0 + 0.9 * ADAPTATION / 100.0 * (1.0 - max(float(eyeBrightnessSmooth.x), float(eyeBrightnessSmooth.y)) / 240.0);
#endif
#if VIGNETTE > 0
	vec2 off = square(uv - 0.5) * vec2(1.0, 1.26);
	light *= 1.0 - (off.x + off.y) * (1.08 - 0.36 * (off.x + off.y)) * VIGNETTE / 100.0;
#endif
	vec3 shown = developed(light);
#if GRAIN > 0
	shown += (ditherAt(gl_FragCoord.xy, frameCounter) - 0.5) * 0.06 * GRAIN / 100.0 * (1.0 - 0.6 * luminance(shown));
#endif
	// Hides the steps between 8 bits
	color = vec4(shown + (ditherAt(gl_FragCoord.xy) - 0.5) / 255.0, 1.0);
}
