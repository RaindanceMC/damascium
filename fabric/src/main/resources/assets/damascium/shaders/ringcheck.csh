// Counts the pixels whose terrain nearby stands in the ring where it is going to end, and those of them that have far terrain at the same
// place. See docs/proof/horizon.md, 6
layout(local_size_x = 16, local_size_y = 16) in;

layout(std430, binding = 9) buffer Counts {
	uint land;
	uint filledLand;
	uint water;
	uint filledWater;
};

uniform sampler2D Near;
uniform sampler2D Far;
uniform mat4 FromNear; // to the camera
uniform mat4 FromFar;
uniform vec2 Ring; // where it begins and ends, in blocks
uniform float Sea; // how high above the camera its surface lies

const int COLUMNS = 8;
// Some packs count the distance along the ground, others not. Up to this slope that is nearly the same
const float FLAT = 0.35;
// How far apart both may be, far terrain consists of larger steps
const float APART = 3.0;
const float APART_PER_BLOCK = 0.05;

vec3 placeOf(sampler2D depths, mat4 fromScreen, ivec2 pixel, vec2 size) {
	vec3 screen = vec3((vec2(pixel) + 0.5) / size, texelFetch(depths, pixel, 0).r);
	vec4 place = fromScreen * vec4(screen * 2.0 - 1.0, 1.0);
	return place.xyz / place.w;
}

void main() {
	ivec2 pixel = ivec2(gl_GlobalInvocationID.xy) * ivec2(COLUMNS, 1);
	ivec2 size = textureSize(Near, 0);
	if (any(greaterThanEqual(pixel, size)) || texelFetch(Near, pixel, 0).r == 1.0) {
		return;
	}
	vec3 near = placeOf(Near, FromNear, pixel, vec2(size));
	float away = length(near.xz);
	if (away < Ring.x || away > Ring.y || abs(near.y) > FLAT * away) {
		return;
	}
	bool isFilled = texelFetch(Far, pixel, 0).r < 1.0
			&& distance(near, placeOf(Far, FromFar, pixel, vec2(size))) < APART + APART_PER_BLOCK * away;
	if (abs(near.y - Sea) < 0.3) {
		atomicAdd(water, 1u);
		atomicAdd(filledWater, isFilled ? 1u : 0u);
	} else {
		atomicAdd(land, 1u);
		atomicAdd(filledLand, isFilled ? 1u : 0u);
	}
}
