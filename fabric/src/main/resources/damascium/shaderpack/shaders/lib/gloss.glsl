// What shines and what is wet
#include "/lib/mirror.glsl"

uniform sampler2D smoke;
uniform sampler2D colortex3;
uniform mat4 gbufferModelView;
uniform mat4 gbufferPreviousModelView;
uniform mat4 gbufferPreviousProjection;
uniform vec3 previousCameraPosition;
uniform float rainy;

struct Gloss {
	float mirror; // how much is mirrored when looking straight at it
	float polish; // how much more at a flat angle, and how small the light of the sun gets on it
	vec3 tint;
};

Gloss glossOf(int material, vec3 paint) {
	float bright = luminance(paint);
	Gloss gloss = Gloss(0.0, 0.0, vec3(1.0));
	if (material == METAL) {
		gloss = Gloss(0.34 + 0.30 * bright, 0.55, mix(vec3(1.0), paint / max(max(paint.r, max(paint.g, paint.b)), 0.01), 0.85));
	} else if (material == POLISHED) {
		gloss = Gloss(0.045, 0.55, vec3(1.0));
	} else if (material == ICE) {
		gloss = Gloss(0.06, 0.80, vec3(1.0));
	} else if (material == GEM) {
		gloss = Gloss(0.12 + 0.2 * bright, 0.60, mix(vec3(1.0), paint / max(max(paint.r, max(paint.g, paint.b)), 0.01), 0.4));
	}
	gloss.mirror *= SHINE / 100.0;
	gloss.polish *= min(SHINE / 100.0, 1.2);
	return gloss;
}

// The same as a resource pack says it. From 230 on it is a metal, which mirrors in its own color
Gloss glossOfMap(float smooth_, float mirror, vec3 paint) {
	bool isMetal = mirror > 229.5 / 255.0;
	float polish = square(smooth_);
	vec3 tint = isMetal ? paint / max(max(paint.r, max(paint.g, paint.b)), 0.01) : vec3(1.0);
	return Gloss((isMetal ? 0.75 : mirror) * polish * min(SHINE / 100.0, 1.3), polish * min(SHINE / 100.0, 1.0), tint);
}

// How much water stands here, in the hollows of a ground that is flat otherwise
float puddleAt(vec3 world, float open) {
	float grown = wetness * rainy * smoothstep(0.90, 0.97, open);
	if (grown <= 0.0) {
		return 0.0;
	}
	float hollow = textureLod(smoke, world.xz / 41.0, 0.0).r * 0.65 + textureLod(smoke, world.xz / 11.0, 0.0).g * 0.35;
	return smoothstep(0.0, 0.08, hollow - 1.0 + 0.42 * PUDDLES / 100.0 * grown);
}

// Slopes of the rings that drops make
vec2 rings(vec2 at, float time) {
	vec2 slope = vec2(0.0);
	for (int i = 0; i < 3; i++) {
		vec2 cell = floor(at);
		float turn = time * 1.5 + random(cell) * 10.0;
		float number = floor(turn);
		float age = turn - number;
		vec2 off = fract(at) - 0.5 - 0.5 * (vec2(random(cell + number * 0.37), random(cell - number * 0.71)) - 0.5);
		float away = length(off);
		float ring = (away - age * 0.40) * 30.0;
		slope += off / max(away, 1e-3) * sin(ring) * exp(-0.12 * ring * ring) * square(1.0 - age);
		at = at * 1.31 + 17.3;
	}
	return slope;
}

// What is mirrored, taken from the last picture. Alpha says how sure it is
vec4 mirroredBefore(vec3 view, vec3 direction, float dither) {
	vec2 uv;
	float there;
	float sure = mirrorSearch(view, direction, dither, uv, there);
	if (sure <= 0.0) {
		return vec4(0.0);
	}
	vec3 found = vec3((uv * 2.0 - 1.0) * there / vec2(gbufferProjection[0].x, gbufferProjection[1].y), -there);
	vec4 before = gbufferPreviousProjection * (gbufferPreviousModelView * vec4(toScene(found) + cameraPosition - previousCameraPosition, 1.0));
	vec2 old = before.xy / before.w * 0.5 + 0.5;
	return old == clamp(old, 0.0, 1.0) ? vec4(textureLod(colortex3, old, 0.0).rgb, sure) : vec4(0.0);
}
