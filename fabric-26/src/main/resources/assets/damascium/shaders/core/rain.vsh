#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>
#include <minecraft:sample_lightmap.glsl>

// One streak of a curtain, see docs/PROOF.md, lemma 35
layout(location = 0) in vec4 Start; // left x, top, left z, and where that is in the picture
layout(location = 1) in vec4 End; // right x, bottom, right z
layout(location = 2) in vec4 Across; // where left and right are in the picture, and the tile
layout(location = 3) in vec4 Color;
layout(location = 4) in ivec2 Light;

layout(std140) uniform Streaks {
	vec4 Boxes[64];
};

#ifndef OIT_ALPHA_ONLY
uniform sampler2D Sampler2;
#endif

// Of the two triangles of a streak
const int CORNERS[6] = int[6](0, 1, 2, 2, 3, 0);

layout(location = 0) out vec2 at;
layout(location = 1) out vec2 place;
layout(location = 2) flat out vec4 paint;
// How far away the four corners of the curtain are
layout(location = 3) flat out vec4 balls;
layout(location = 4) flat out vec4 cylinders;

void main() {
	vec4 streak = Boxes[gl_VertexIndex / 6];
	int corner = CORNERS[gl_VertexIndex % 6];
	vec2 first = vec2(Across.x, Start.w);
	vec2 last = vec2(Across.y, End.w);
	at = clamp(Across.zw + vec2(corner == 1 || corner == 2 ? streak.z : streak.x, corner >= 2 ? streak.w : streak.y), first, last);
	place = (at - first) / (last - first);
	gl_Position = ProjMat * ModelViewMat * vec4(mix(Start.xyz, End.xyz, place.xyx), 1.0);
	vec3 rightTop = vec3(End.x, Start.y, End.z);
	vec3 leftBottom = vec3(Start.x, End.y, Start.z);
	balls = vec4(fog_spherical_distance(Start.xyz), fog_spherical_distance(rightTop), fog_spherical_distance(End.xyz),
		fog_spherical_distance(leftBottom));
	cylinders = vec4(fog_cylindrical_distance(Start.xyz), fog_cylindrical_distance(rightTop), fog_cylindrical_distance(End.xyz),
		fog_cylindrical_distance(leftBottom));
	paint = Color;
#ifndef OIT_ALPHA_ONLY
	paint *= sample_lightmap(Sampler2, Light);
#endif
}
