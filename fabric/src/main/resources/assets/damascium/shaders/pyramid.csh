// Farthest depth of 8x8 pixels, then of 16x16 and 32x32, all in one go: neighbours pass their results on through shared
// memory, so the GPU never has to wait between the levels. With CONTINUED the same three steps start from the last level.
// Texels outside of the screen count as near, they never keep anything visible.
layout(local_size_x = 4, local_size_y = 4) in;
#ifndef VULKAN
layout(r32f, binding = 0) writeonly uniform image2D Fine;
layout(r32f, binding = 1) writeonly uniform image2D Middle;
layout(r32f, binding = 2) writeonly uniform image2D Coarse;
uniform sampler2D Source;
uniform int Level;
uniform ivec2 SourceSize;
const float NEAREST = 0.0;

float depthAt(ivec2 at) {
	return texelFetch(Source, at, Level).r;
}

vec4 fourAround(vec2 at) {
	return textureGather(Source, at);
}

void keepFine(ivec2 at, float value) {
	imageStore(Fine, at, vec4(value));
}

void keepMiddle(ivec2 at, float value) {
	imageStore(Middle, at, vec4(value));
}

void keepCoarse(ivec2 at, float value) {
	imageStore(Coarse, at, vec4(value));
}
#endif

shared float farthest[4][4];

float depth(ivec2 at) {
	return all(lessThan(at, SourceSize)) ? depthAt(at) : NEAREST;
}

float most(vec4 four) {
	return max(max(four.x, four.y), max(four.z, four.w));
}

void main() {
	ivec2 at = ivec2(gl_GlobalInvocationID.xy);
	ivec2 here = ivec2(gl_LocalInvocationID.xy);
	float value = NEAREST;
#ifdef CONTINUED
	for (int i = 0; i < 4; i++) {
		value = max(value, depth(at * 2 + ivec2(i & 1, i >> 1)));
	}
#else
	ivec2 first = at * 8;
	if (all(lessThanEqual(first + 8, SourceSize))) {
		vec2 texel = 1.0 / vec2(SourceSize);
		for (int i = 0; i < 16; i++) {
			value = max(value, most(fourAround((vec2(first + 2 * ivec2(i & 3, i >> 2)) + 1.0) * texel)));
		}
	} else {
		for (int i = 0; i < 64; i++) {
			value = max(value, depth(first + ivec2(i & 7, i >> 3)));
		}
	}
#endif
	keepFine(at, value);
	farthest[here.y][here.x] = value;
	memoryBarrierShared();
	barrier();
	if ((here.x & 1) == 0 && (here.y & 1) == 0) {
		value = most(vec4(value, farthest[here.y][here.x + 1], farthest[here.y + 1][here.x], farthest[here.y + 1][here.x + 1]));
		keepMiddle(at >> 1, value);
		farthest[here.y][here.x] = value;
	}
	memoryBarrierShared();
	barrier();
	if (here == ivec2(0)) {
		value = most(vec4(value, farthest[0][2], farthest[2][0], farthest[2][2]));
		keepCoarse(at >> 2, value);
	}
}
