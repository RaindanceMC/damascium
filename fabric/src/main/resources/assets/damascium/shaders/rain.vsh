// One streak of a curtain, see docs/PROOF.md, lemma 35
layout(location = 0) in vec4 Start; // left x, top, left z, and where that is in the picture
layout(location = 1) in vec4 End; // right x, bottom, right z
layout(location = 2) in vec4 Across; // where left and right are in the picture, and the tile
layout(location = 3) in vec4 Color;
layout(location = 4) in ivec2 Light;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform int FogShape;
uniform sampler2D Sampler2;
uniform vec4 Streaks[64];

out vec2 texCoord0;
out vec2 place;
flat out vec4 vertexColor;
flat out vec4 distances;

float fogDistance(vec3 pos) {
	return FogShape == 0 ? length(pos) : max(length(pos.xz), abs(pos.y));
}

void main() {
	vec4 streak = Streaks[gl_VertexID >> 2];
	int corner = gl_VertexID & 3;
	vec2 first = vec2(Across.x, Start.w);
	vec2 last = vec2(Across.y, End.w);
	texCoord0 = clamp(Across.zw + vec2(corner == 1 || corner == 2 ? streak.z : streak.x, corner >= 2 ? streak.w : streak.y), first, last);
	place = (texCoord0 - first) / (last - first);
	vec3 pos = mix(Start.xyz, End.xyz, place.xyx);
	gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);
	distances = vec4(fogDistance(Start.xyz), fogDistance(vec3(End.x, Start.y, End.z)), fogDistance(End.xyz), fogDistance(vec3(Start.x, End.y, Start.z)));
	vertexColor = Color * texelFetch(Sampler2, Light / 16, 0);
}
