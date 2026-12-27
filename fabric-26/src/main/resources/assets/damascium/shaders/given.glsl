// In front of cull.csh and pick.csh: what they get as single uniforms with OpenGL. See Visibility
const int LAYERS = 2;
#ifdef CLASSIC_DEPTH
const float NEAREST = 0.0; // a depth right in front of the camera
#else
const float NEAREST = -1.0; // depths have their sign changed, see docs/PROOF.md, lemma 22
#endif

layout(push_constant) uniform Run {
	int Total;
	int Region;
};

layout(std140, binding = 7) uniform Given {
	mat4 ViewProjection;
	vec4 Magnitude;
	vec4 Planes[6];
	ivec4 ListStarts;
	vec3 Eye; // from the camera
	float Snap;
	vec3 CameraOffset;
	int Chunks;
	ivec3 CameraBlock;
	int Levels;
	vec2 ClipDepthOf;
	vec2 ScreenSize;
	ivec2 PyramidSize;
	vec4 Loose; // how many blocks the wind may move a corner, by layer
	vec3 Tilt; // and how far it may turn faces
	float TiltReach;
	float LooseShift; // how many blocks more for each block of distance, because a shader pack may shift the picture
};
#ifdef CLASSIC_DEPTH
#define DepthOf vec2(ClipDepthOf.x * 0.5 + 0.5, ClipDepthOf.y * 0.5) // from -1 to 1, stored as 0 to 1
#else
#define DepthOf ClipDepthOf
#endif
#define LoosePerBlock vec2(LooseShift)
const bool IsProbed = false;
const ivec4 found = ivec4(0);

layout(std430, binding = 8) readonly buffer Pyramid { float pyramid[]; };

#include "levels.glsl"

float farthestAt(ivec2 at, int level) {
	return pyramid[placeOf(PyramidSize, at, level)];
}
