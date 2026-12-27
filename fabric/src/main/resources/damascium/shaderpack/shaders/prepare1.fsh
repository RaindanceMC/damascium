#version 330 compatibility
// Draws what lib/night.glsl describes. Every picture works on a quarter of the pixels and mixes a bit of it with what is there already
#include "/lib/common.glsl"
#include "/lib/night.glsl"

uniform sampler2D smoke;
uniform float frameTimeCounter;
uniform int frameCounter;
uniform bool hasSkylight;

in vec2 uv;

/* RENDERTARGETS: 9 */
layout(location = 0) out vec3 light;

const int PLACES_ALONG = 28;

vec4 smokeAt(vec2 at) {
	return textureLod(smoke, at, 0.0);
}

// The mipmap whose noise has no details any more
const float SOFT = 4.0;

// Curtains of light that hang in the sky, made of columns. Heights and distances are counted in heights of their lower edge
vec3 aurora(vec3 direction, float dither) {
	const float COLUMNS = 7.5;
	const float TOP = 1.4;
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
		float above = TOP * part * part;
		// One flows into the next, or the edges of all columns to the north would be one line up to the zenith
		vec2 place = way * (1.0 + above) * COLUMNS;
		vec2 column = (floor(place) + smoothstep(0.0, 1.0, fract(place))) / COLUMNS;
		// A curtain hangs where wide, soft noise crosses its middle
		vec2 fold = textureLod(smoke, column * 0.030 + tonight + time * vec2(0.0005, 0.0003), SOFT).rg - 0.5;
		float field = textureLod(smoke, column * 0.032 + fold * 0.13 + tonight.yx + time * vec2(0.0004, -0.0003), SOFT).b - 0.5;
		float curtain = clamp(1.0 - abs(field) / 0.028, 0.0, 1.0);
		if (curtain <= 0.0) {
			continue;
		}
		float lit = 0.12 + 0.88 * smoothstep(0.3, 0.7, textureLod(smoke, column * 0.035 - tonight.yx - time * vec2(0.0009, 0.0), SOFT).a);
		float ray = smoothstep(0.1, 0.9, textureLod(smoke, column * 0.83 + time * vec2(0.0023, -0.0017), 0.0).r);
		float veil = exp(-above * mix(5.0, 2.2, ray)) * smoothstep(0.0, 0.35, above);
		sum += (low * exp(-above * 10.0) * 2.2 + high * veil) * (curtain * lit * (0.2 + 1.1 * ray) * part);
	}
	// Far away the air is in front of them
	return sum * (2.0 * TOP * 5.0 / float(PLACES_ALONG)) * exp(-length(way) * 0.13) * smoothstep(0.03, 0.16, direction.y);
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
	vec3 color = vec3(0.0);
	if (!hasSkylight) {
		color = END_NEBULA > 0 ? endNebula(direction) * END_NEBULA / 100.0 : color;
	} else if (auroraTonight() > 0.0) {
		float dither = ditherAt(gl_FragCoord.xy + 5.588238 * float(frameCounter / 4 & 63));
		color = aurora(direction, dither) * auroraTonight();
	}
	light = mix(sound(texelFetch(colortex9, ivec2(gl_FragCoord.xy), 0).rgb), color, 0.12);
}
