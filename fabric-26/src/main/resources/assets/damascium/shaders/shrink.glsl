// In front of pyramid.csh: where it reads and writes. See Visibility
#ifdef CLASSIC_DEPTH
const float NEAREST = 0.0; // a depth right in front of the camera
const float SIGN = 1.0;
#else
const float NEAREST = -1.0; // depths have their sign changed, see docs/PROOF.md, lemma 22
const float SIGN = -1.0;
#endif

layout(push_constant) uniform Run {
	ivec2 SourceSize;
	ivec2 PyramidSize;
};

layout(std430, binding = 1) buffer Pyramid { float pyramid[]; };

#include "levels.glsl"

#ifdef CONTINUED
const int FIRST = 3;

float depthAt(ivec2 at) {
	return pyramid[placeOf(PyramidSize, at, FIRST - 1)];
}
#else
const int FIRST = 0;
layout(binding = 0) uniform sampler2D Source;

float depthAt(ivec2 at) {
	return SIGN * texelFetch(Source, at, 0).r;
}

vec4 fourAround(vec2 at) {
	return SIGN * textureGather(Source, at);
}
#endif

void keepFine(ivec2 at, float value) {
	pyramid[placeOf(PyramidSize, at, FIRST)] = value;
}

void keepMiddle(ivec2 at, float value) {
	pyramid[placeOf(PyramidSize, at, FIRST + 1)] = value;
}

void keepCoarse(ivec2 at, float value) {
	pyramid[placeOf(PyramidSize, at, FIRST + 2)] = value;
}
