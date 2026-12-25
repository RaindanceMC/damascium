// Places the corners of far terrain without a shader pack, and lights them like Minecraft does
#define DAMASCIUM_STILL
// Two programs draw the same face, it has to lie at the same place
invariant gl_Position;

uniform mat4 ViewProjection;
uniform sampler2D Sampler2;

// Distant Horizons moves corners a bit to the side, so that neighbours do not flicker: 0 stays, 1 forward, 3 back
float iris_push(uint bits) {
	return (bits & 1u) == 0u ? 0.0 : (bits & 2u) == 0u ? 0.01 : -0.01;
}
#include "farpack.glsl"

out vec3 from;
flat out vec4 vertexColor;
flat out uvec2 pattern;
flat out float isWater;
#ifdef AIR
flat out float underneath; // how much of the sky is there
uniform float LampsHide;
#endif
#ifdef CLEAR
// The plane of the face along its axis, and where in there it begins and ends
flat out float plane;
flat out vec2 low;
flat out vec2 high;
#else
out vec2 onFace;
#endif

void main() {
	damascium_inputs();
	from = damascium_from;
	gl_Position = ViewProjection * vec4(from, 1.0);
	// Not the middle of a texel but the edge below it, where Minecraft looks as well. So even daylight is a bit darker than the last one
	vec2 light = max(vec2(iris_Place.w >> 4 & 15u, iris_Place.w & 15u), 0.5) / 16.0;
	vertexColor = iris_Color * textureLod(Sampler2, light, 0.0);
	pattern = damascium_pattern;
#ifdef AIR
	vec2 of = vec2(iris_Place.w >> 4 & 15u, iris_Place.w & 15u) / 15.0;
	underneath = smoothstep(0.7, 1.0, of.y) * (1.0 - LampsHide * smoothstep(0.3, 0.9, of.x));
#endif
#ifdef CLEAR
	plane = farOnPlane(damascium_low, iris_Extra.y).z;
	low = farOnPlane(damascium_low, iris_Extra.y).xy;
	high = farOnPlane(damascium_high, iris_Extra.y).xy;
#else
	onFace = damascium_onFace;
#endif
	isWater = iris_Extra.x == FAR_WATER ? 1.0 : 0.0;
	damascium_outputs();
}
