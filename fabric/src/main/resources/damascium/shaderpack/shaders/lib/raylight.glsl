// The light that deferred1*.csh have found, for the program that lights the picture
#include "/lib/raypixels.glsl"
uniform sampler2D rayedNow;

// As above, but what comes from the sky and is thrown back by the ground is known. Alpha is 0 where no ray has been
vec4 rayedAt(ivec2 pixel, vec3 scene, vec3 normal) {
#if RAY_LIGHT == 1
	// The closest of the larger pixels that show the same surface
	ivec2 size = textureSize(depthtex0, 0);
	ivec2 last = textureSize(rayedNow, 0) - 1;
	vec2 at = vec2(pixel) / float(RAY_PIXEL);
	vec2 part = fract(at);
	vec4 sum = vec4(0.0);
	float weights = 1e-5;
	for (int i = 0; i < 4; i++) {
		ivec2 next = ivec2(i & 1, i >> 1);
		ivec2 from = min(ivec2(at) + next, last);
		vec4 light = texelFetch(rayedNow, from, 0);
		ivec2 full = min(from * RAY_PIXEL, size - 1);
		vec3 place = toScene(toView((vec2(full) + 0.5) / vec2(size), texelFetch(depthtex0, full, 0).r, gbufferProjectionInverse));
		vec2 share = mix(1.0 - part, part, vec2(next)) + 0.02;
		float weight = share.x * share.y * exp(-square(dot(place - scene, normal) / (0.03 + 0.004 * length(scene)))) * step(0.5, light.a) + 1e-6;
		sum += light * weight;
		weights += weight;
	}
	sum /= weights;
	return vec4(sum.rgb, saturate(sum.a * 100.0));
#else
	vec4 light = texelFetch(rayedNow, pixel, 0);
	return vec4(light.rgb, step(0.5, light.a));
#endif
}

vec3 lightOfRays(vec3 normal, vec2 levels, float occlusion, vec3 rayed) {
#ifdef LAMPS
	// The rest is in the light of the rays, with its shadows
	levels.x = min(levels.x, 0.42);
#endif
	vec3 torch = torchColor * torchLight(levels.x) * (0.86 + 0.14 * abs(normal.y));
	vec3 light = (rayed + LEAST_LIGHT) * mix(1.0, occlusion, 0.35 * CORNER_SHADE / 100.0) + torch * mix(1.0, occlusion, 0.7 * CORNER_SHADE / 100.0);
	return max(light, vec3(brightestDark() * (0.95 + 0.20 * normal.y) * mix(1.0, occlusion, 0.6)));
}
