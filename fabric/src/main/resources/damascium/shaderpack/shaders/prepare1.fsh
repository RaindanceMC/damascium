#version 330 compatibility
// Draws what lib/night.glsl describes. Every picture works on a quarter of the pixels and mixes a bit of it with what is there already
#include "/lib/common.glsl"
#include "/lib/night.glsl"

uniform sampler2D smoke;
uniform mat4 gbufferModelViewInverse;
uniform vec3 sunPosition;
uniform float frameTimeCounter;
uniform int frameCounter;
uniform bool hasSkylight;

in vec2 uv;

/* RENDERTARGETS: 9 */
layout(location = 0) out vec4 light;

const int PLACES_ALONG = 28;

vec4 smokeAt(vec2 at) {
	return textureLod(smoke, at, 0.0);
}

// Curtains of light that hang in the sky. Heights and distances are counted in heights of their lower edge
vec3 aurora(vec3 direction, float dither) {
	float time = frameTimeCounter * AURORA_SPEED / 100.0;
	float day = float(worldDay % 997);
	vec2 tonight = vec2(random(day + 0.7), random(day + 0.9));
	vec2 way = direction.xz / max(direction.y, 0.02);
	vec3 low;
	vec3 high;
	auroraColors(low, high);
	vec3 sum = vec3(0.0);
	for (int i = 0; i < PLACES_ALONG; i++) {
		// Close steps at the lower edge, which is the sharpest
		float part = (float(i) + dither) / float(PLACES_ALONG);
		float above = 1.5 * part * part;
		vec2 at = way * (1.0 + above);
		vec2 fold = smokeAt(at * 0.021 + tonight + time * vec2(0.0005, 0.0003)).rg - 0.5;
		fold += 0.30 * (smokeAt(at * 0.075 - tonight + time * vec2(-0.0011, 0.0009)).gb - 0.5);
		// A curtain hangs where the noise crosses its middle
		float field = smokeAt((at + fold * 5.0) * vec2(0.016, 0.034) + tonight.yx + time * 0.0002).b - 0.5;
		float curtain = exp(-square(field / 0.036));
		if (curtain < 0.01) {
			continue;
		}
		float lit = smoothstep(0.25, 0.80, smokeAt(at * 0.030 - tonight.yx - time * vec2(0.0008, 0.0)).a);
		float rays = smokeAt(at * 0.45 + time * vec2(0.0017, -0.0012)).r * 0.6 + smokeAt(at * 1.30 - time * vec2(0.0021, 0.0016)).g * 0.4;
		rays = smoothstep(0.25, 0.85, rays);
		float edge = smoothstep(0.0, 0.05, above) * exp(-above * mix(9.0, 4.0, rays));
		float veil = smoothstep(0.02, 0.35, above) * exp(-above * mix(4.0, 1.3, rays)) * (0.15 + rays);
		sum += (low * edge * (0.35 + rays) * 1.5 + high * veil * 1.35) * curtain * lit * part;
	}
	// Far away the air is in front of them
	return sum * (3.0 / float(PLACES_ALONG)) * 4.6 * exp(-length(way) * 0.10) * smoothstep(0.03, 0.16, direction.y);
}

vec3 milkyWay(vec3 direction, vec3 sun) {
	vec3 star = toStars(direction, sun);
	float beside = besideMilkyWay(star);
	// Around the band and across it. The noise repeats itself, so it has no seam behind the player
	vec3 first = normalize(cross(MILKY_WAY_POLE, vec3(0.0, 0.0, 1.0)));
	vec2 at = vec2(atan(dot(star, cross(MILKY_WAY_POLE, first)), dot(star, first)) / (2.0 * PI), beside);
	vec4 rough = smokeAt(at * vec2(1.0, 0.7));
	vec4 fine = smokeAt(at * vec2(2.0, 1.9) + (rough.rg - 0.5) * 0.07);
	vec4 dust = smokeAt(at * vec2(5.0, 4.1) + (fine.ba - 0.5) * 0.09);
	float shape = beside + (rough.r - 0.5) * 0.10 + (fine.g - 0.5) * 0.04;
	float wide = 0.13 + 0.09 * rough.g;
	float band = exp(-square(shape / wide)) * (0.35 + 0.65 * fine.r);
	float core = exp(-square(shape / (0.45 * wide))) * (0.45 + 0.55 * dust.g);
	// Dark clouds lie in front of its middle, here and there as one long rift
	float rift = exp(-square((shape - 0.03 + (fine.a - 0.5) * 0.12) / 0.035)) * smoothstep(0.25, 0.60, rough.a);
	float dark = saturate(rift + 0.8 * smoothstep(0.55, 0.85, fine.b * 0.5 + dust.r * 0.5) * core);
	vec3 color = band * vec3(0.30, 0.42, 0.90) + core * vec3(0.80, 0.78, 0.86);
	// Glowing gas in a few places
	color += vec3(0.85, 0.22, 0.52) * smoothstep(0.80, 0.98, fine.b) * band * 0.45;
	return color * (1.0 - 0.72 * dark) * smoothstep(0.0, 0.40, direction.y);
}

// Swathes that wind around the middle of the End, with rays of light from there
vec3 endNebula(vec3 direction) {
	float time = frameTimeCounter;
	vec2 at = direction.xz / (0.55 + direction.y);
	vec2 pull = (smokeAt(at * 0.050 + time * vec2(0.0005, -0.0003)).rg - 0.5) * 0.09;
	vec4 wide = smokeAt(at * 0.062 + pull - time * 0.0003);
	vec4 middle = smokeAt(at * 0.150 + pull * 2.2 + time * vec2(-0.0004, 0.0006));
	vec4 fine = smokeAt(at * 0.410 + pull * 4.0 + time * vec2(0.0007, 0.0004));
	vec4 finest = smokeAt(at * 1.030 + pull * 7.0);
	vec4 gas = wide * 0.46 + middle.brag * 0.28 + fine.gbar * 0.17 + finest.abgr * 0.09;
	vec3 color = square(smoothstep(0.46, 0.86, gas.r)) * mix(vec3(0.42, 0.12, 0.92), vec3(0.98, 0.32, 0.70), smoothstep(0.42, 0.68, gas.g)) * 1.25;
	color += square(smoothstep(0.44, 0.90, gas.b)) * vec3(0.07, 0.30, 0.62);
	// Dark clouds in front of it
	color *= 1.0 - 0.75 * smoothstep(0.52, 0.72, gas.a);
	float around = atan(direction.z, direction.x) / (2.0 * PI);
	float ray = square(smokeAt(vec2(around * 2.0, time * 0.0012)).r) * smokeAt(vec2(around * 5.0, 0.3 - time * 0.0019)).g;
	// Below the horizon it is the same once more, which must not catch the eye
	color *= 0.12 + 0.88 * smoothstep(0.02, 0.40, direction.y);
	return color * 0.15 + vec3(0.50, 0.26, 0.95) * ray * 0.16 * exp(-6.0 * direction.y);
}

void main() {
	ivec2 block = ivec2(gl_FragCoord.xy) / 2 % 2;
	vec2 disc = (uv - 0.5) / DISC;
	float out_ = dot(disc, disc);
	if (block.x + block.y * 2 != frameCounter % 4 || out_ > 1.05) {
		discard;
	}
	vec3 direction = vec3(disc * 2.0, 1.0 - out_).xzy / (1.0 + out_);
	if (!hasSkylight) {
		light = vec4(endNebula(direction) * END_NEBULA / 100.0, 0.12);
		return;
	}
	vec3 color = vec3(0.0);
#if MILKY_WAY > 0
	vec3 sun = normalize(mat3(gbufferModelViewInverse) * sunPosition);
	color += milkyWay(direction, sun) * vec3(0.8, 0.9, 1.25) * 0.060 * MILKY_WAY / 100.0;
#endif
	float tonight = auroraTonight();
	if (tonight > 0.0) {
		float dither = ditherAt(gl_FragCoord.xy + 5.588238 * float(frameCounter / 4 & 63));
		color += aurora(direction, dither) * tonight;
	}
	light = vec4(color, 0.12);
}
