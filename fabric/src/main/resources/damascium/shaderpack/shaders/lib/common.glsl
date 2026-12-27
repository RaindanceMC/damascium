#include "/lib/options.glsl"

// Both need the blocks around the player, see voxels.glsl
#if RAY_LIGHT > 0 || RAY_MIRRORS > 0 || SUN_RAYS > 1
#define RAYS
#endif
#if RAY_LIGHT > 0 && RAY_LAMPS > 0
#define LAMPS
#endif
#if COLORED_LIGHT > 0 || LIGHT_FOG > 0 || defined RAYS
#define VOXELS
#endif

const float PI = 3.14159265;

float saturate(float x) { return clamp(x, 0.0, 1.0); }
vec2 saturate(vec2 x) { return clamp(x, 0.0, 1.0); }
vec3 saturate(vec3 x) { return clamp(x, 0.0, 1.0); }
float square(float x) { return x * x; }
vec2 square(vec2 x) { return x * x; }

// Down to which height the colors of the sky go on, in degrees. The air in front of the land has them too
const float SKY_LOW = -10.0;

// For what a program takes from its own last picture. A broken number would stay in there for good
vec3 sound(vec3 light) { return any(isnan(light)) || any(isinf(light)) ? vec3(0.0) : light; }

float luminance(vec3 color) { return dot(color, vec3(0.2126, 0.7152, 0.0722)); }

// Between the numbers of a texture and amounts of light
vec3 toLight(vec3 color) { return pow(color, vec3(2.2)); }

// So much light is white on the screen, see developed in final.fsh
const float WHITE = 6.5;

// How much light it takes until the screen shows as much as if nobody had developed it
vec3 undeveloped(vec3 light) {
	const float SQUARE = WHITE * WHITE;
	vec3 less = 1.0 - light;
	return 0.5 * SQUARE * (sqrt(less * less + 4.0 / SQUARE * light) - less);
}
vec3 toColor(vec3 light) { return pow(max(light, 0.0), vec3(1.0 / 2.2)); }

// Two numbers from 0 to 1 in one of 16 bits
float pack2(vec2 v) {
	vec2 bytes = floor(clamp(v, 0.0, 1.0) * 255.0 + 0.5);
	return (bytes.x + bytes.y * 256.0) / 65535.0;
}

vec2 unpack2(float number) {
	float both = floor(number * 65535.0 + 0.5);
	float high = floor(both / 256.0);
	return vec2(both - high * 256.0, high) / 255.0;
}

// A direction as a point on an octahedron that is folded open. Those along an axis come back exactly
float packNormal(vec3 n) {
	vec2 at = n.xz / (abs(n.x) + abs(n.y) + abs(n.z));
	if (n.y < 0.0) {
		at = (1.0 - abs(at.yx)) * vec2(at.x >= 0.0 ? 1.0 : -1.0, at.y >= 0.0 ? 1.0 : -1.0);
	}
	return pack2(at * (127.0 / 255.0) + 127.0 / 255.0);
}

vec3 unpackNormal(float number) {
	vec2 at = unpack2(number) * (255.0 / 127.0) - 1.0;
	vec3 n = vec3(at.x, 1.0 - abs(at.x) - abs(at.y), at.y);
	float fold = max(-n.y, 0.0);
	n.xz += vec2(n.x >= 0.0 ? -fold : fold, n.z >= 0.0 ? -fold : fold);
	return normalize(n);
}

// Different in each pixel, and evenly spread among neighbours (Jimenez 2014)
float ditherAt(vec2 pixel) {
	return fract(52.9829189 * fract(dot(pixel, vec2(0.06711056, 0.00583715))));
}

// As above, but another one in each picture, so that several of them have a smooth mean
float ditherAt(vec2 pixel, int frame) {
#ifdef SMOOTHING
	return ditherAt(pixel + 5.588238 * float(frame & 63));
#else
	return ditherAt(pixel);
#endif
}
