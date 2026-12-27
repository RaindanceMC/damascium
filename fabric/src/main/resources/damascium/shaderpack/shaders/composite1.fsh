#version 330 compatibility
// Mixes this picture with those before it. Each of them has looked at another place within the pixels, so edges become smooth. If the
// window has more pixels than the picture, those places fill them one after another
#include "/lib/common.glsl"
#include "/lib/targets.glsl"
#include "/lib/space.glsl"
#include "/lib/jitter.glsl"

uniform sampler2D colortex2;
uniform sampler2D colortex3;
uniform mat4 gbufferPreviousModelView;
uniform mat4 gbufferPreviousProjection;
uniform vec3 cameraPosition;
uniform vec3 previousCameraPosition;

in vec2 uv;

/* RENDERTARGETS: 3 */
layout(location = 0) out vec3 picture;

// Bright pixels count less, or a single one would flicker
vec3 tamed(vec3 light) { return light / (1.0 + luminance(light)); }
vec3 untamed(vec3 light) { return light / max(1.0 - luminance(light), 0.002); }

vec3 toTones(vec3 c) {
	return vec3(dot(c, vec3(0.25, 0.5, 0.25)), dot(c, vec3(0.5, 0.0, -0.5)), dot(c, vec3(-0.25, 0.5, -0.25)));
}

vec3 fromTones(vec3 c) {
	return vec3(c.x + c.y - c.z, c.x + c.z, c.x - c.y - c.z);
}

// Sharper than between four pixels: five looks that together weigh sixteen
vec3 sharpLook(sampler2D from, vec2 uv, vec2 size) {
	vec2 at = uv * size;
	vec2 middle = floor(at - 0.5) + 0.5;
	vec2 f = at - middle;
	vec2 w0 = f * (-0.5 + f * (1.0 - 0.5 * f));
	vec2 w1 = 1.0 + f * f * (-2.5 + 1.5 * f);
	vec2 w2 = f * (0.5 + f * (2.0 - 1.5 * f));
	vec2 w3 = f * f * (-0.5 + 0.5 * f);
	vec2 w12 = w1 + w2;
	vec2 in_ = (middle + w2 / w12) / size;
	vec2 before = (middle - 1.0) / size;
	vec2 after = (middle + 2.0) / size;
	vec4 sum = vec4(textureLod(from, vec2(in_.x, before.y), 0.0).rgb, 1.0) * (w12.x * w0.y)
		+ vec4(textureLod(from, vec2(before.x, in_.y), 0.0).rgb, 1.0) * (w0.x * w12.y)
		+ vec4(textureLod(from, in_, 0.0).rgb, 1.0) * (w12.x * w12.y)
		+ vec4(textureLod(from, vec2(after.x, in_.y), 0.0).rgb, 1.0) * (w3.x * w12.y)
		+ vec4(textureLod(from, vec2(in_.x, after.y), 0.0).rgb, 1.0) * (w12.x * w3.y);
	return max(sum.rgb / sum.a, 0.0);
}

void main() {
	// Of the picture, and of what this pass draws into
	vec2 size = vec2(viewWidth, viewHeight);
	vec2 window = isEnlarged() ? vec2(textureSize(colortex3, 0)) : size;
#ifdef SMOOTHING
	vec2 moved = jitter() * 0.5 * size;
	ivec2 at = min(ivec2(isEnlarged() ? uv * size + moved : gl_FragCoord.xy), ivec2(size) - 1);
	// The nearest of the neighbours says how the edge moves
	ivec2 nearest = at;
	float least = texelFetch(depthtex0, at, 0).r;
	const ivec2 AROUND[4] = ivec2[4](ivec2(-1, -1), ivec2(1, -1), ivec2(-1, 1), ivec2(1, 1));
	for (int i = 0; i < 4; i++) {
		float depth = texelFetch(depthtex0, clamp(at + AROUND[i], ivec2(0), ivec2(size) - 1), 0).r;
		if (depth < least) {
			least = depth;
			nearest = at + AROUND[i];
		}
	}
	vec3 view;
	int seen = seenAt((vec2(nearest) + 0.5) / size, depthtex0, 1.0, view);
	vec3 scene = toScene(view);
	vec2 old = uv;
	if (least > 0.56) {
		vec3 then = seen == NOTHING ? normalize(scene) * 1e5 : scene + (cameraPosition - previousCameraPosition);
		vec4 before = gbufferPreviousProjection * (gbufferPreviousModelView * vec4(then, 1.0));
		old = before.xy / before.w * 0.5 + 0.5 + uv - (vec2(nearest) + 0.5) / size;
	}
	vec3 mean = vec3(0.0);
	vec3 squares = vec3(0.0);
	vec3 close = vec3(0.0);
	float weights = 0.0;
	float closest = 0.0;
	for (int y = -1; y <= 1; y++) {
		for (int x = -1; x <= 1; x++) {
			vec3 c = toTones(tamed(texelFetch(colortex2, clamp(at + ivec2(x, y), ivec2(0), ivec2(size) - 1), 0).rgb));
			mean += c;
			squares += c * c;
			// How far this pixel's look was from the middle of the one that is drawn here, in pixels of the window
			vec2 off = (vec2(at + ivec2(x, y)) + 0.5 - moved - uv * size) * window / size;
			float weight = exp(-1.9 * dot(off, off));
			close += c * weight;
			weights += weight;
			closest = max(closest, weight);
		}
	}
	mean /= 9.0;
	vec3 spread = sqrt(max(squares / 9.0 - mean * mean, 0.0)) * 1.25;
	vec3 fresh = isEnlarged() ? close / max(weights, 1e-4) : toTones(tamed(texelFetch(colortex2, at, 0).rgb));
	if (old == clamp(old, 0.0, 1.0)) {
		vec3 history = toTones(tamed(sound(sharpLook(colortex3, old, window))));
		// What none of the neighbours looks like any more was something else
		vec3 off = history - mean;
		vec3 parts = abs(off / max(spread, 1e-4));
		float most = max(parts.x, max(parts.y, parts.z));
		history = most > 1.0 ? mean + off / most : history;
		float speed = length((old - uv) * window);
		float kept = 0.90 - 0.12 * saturate(speed / 12.0);
		// A look that was far off says little about this pixel, the next one will be closer
		fresh = mix(fresh, history, isEnlarged() ? 1.0 - (1.0 - kept) * max(closest, 0.12) : kept);
	}
	picture = untamed(max(fromTones(fresh), 0.0));
#else
	picture = textureLod(colortex2, uv, 0.0).rgb;
#endif
}
