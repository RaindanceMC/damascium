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

// As in FarTextures: where it is in the atlas, and what makes it 1 on average
struct FarTexture { vec4 area; vec4 perMean; };
layout(std430, binding = 13) readonly buffer Textures { FarTexture textures[]; };

out vec3 from;
out vec2 onTexture;
flat out vec4 vertexColor;
flat out vec4 area;
flat out vec4 perMean;

// One texture for each block, the way it lies on whole ones
vec2 textured(vec3 place, uint side) {
	return side == 0u ? vec2(place.x, -place.z) : side == 1u ? place.xz : side == 2u ? -place.xy : side == 3u ? vec2(place.x, -place.y)
		: side == 4u ? vec2(place.z, -place.y) : -place.zy;
}

void main() {
	damascium_inputs();
	from = damascium_from;
#ifdef PLANTS
	// The sheet goes through the middle of the blocks and not along their side
	from -= vec3(iris_Extra.y == 5u, 0.0, iris_Extra.y == 3u) * 0.5;
#endif
	gl_Position = ViewProjection * vec4(from, 1.0);
	// Not the middle of a texel but the edge below it, where Minecraft looks as well. So even daylight is a bit darker than the last one
	vec2 light = max(vec2(iris_Place.w >> 4 & 15u, iris_Place.w & 15u), 0.5) / 16.0;
	vertexColor = iris_Color * textureLod(Sampler2, light, 0.0);
	onTexture = textured(from + damascium_CameraOffset, iris_Extra.y);
	area = damascium_texture == 0u ? vec4(0.0) : textures[damascium_texture].area;
	perMean = damascium_texture == 0u ? vec4(0.0) : textures[damascium_texture].perMean;
	damascium_outputs();
}
