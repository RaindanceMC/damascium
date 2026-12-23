// Two triangles per face, unpacked from CloudCells
#ifdef OLD
uniform usamplerBuffer Faces;
#define FACE(i) texelFetch(Faces, i).xy
#else
layout(std430, binding = 0) readonly buffer Faces { uvec2 faces[]; };
#define FACE(i) faces[i]
#endif
#include "colour.glsl"

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec3 Offset;
uniform vec3 CloudColor;
uniform int Shaded;
uniform int FogShape;

out float vertexDistance;
out vec4 vertexColor;

const vec2 CORNERS[6] = vec2[6](vec2(0, 0), vec2(1, 0), vec2(1, 1), vec2(1, 1), vec2(0, 1), vec2(0, 0));
const float SHADE[6] = float[6](0.7, 1.0, 0.9, 0.9, 0.8, 0.8);

void main() {
	uvec2 face = FACE(gl_VertexID / 6);
	vec2 corner = CORNERS[gl_VertexID % 6];
	uint side = face.x >> 16;
	vec3 unit = side < 2u ? vec3(corner.x, side, corner.y) : side < 4u ? vec3(side - 2u, corner) : vec3(corner, side - 4u);
	vec3 cell = vec3(int(face.x & 0xFFu) - 64, 0, int((face.x >> 8) & 0xFFu) - 64);
	vec4 pos = ModelViewMat * vec4((cell + unit) * vec3(12, 4, 12) + Offset, 1.0);
	gl_Position = ProjMat * pos;
	vertexDistance = FogShape == 0 ? length(pos.xyz) : max(length(pos.xz), abs(pos.y));
	vertexColor = colour(face.y) * vec4(CloudColor * (Shaded == 1 ? SHADE[side] : 1.0), 0.8);
}
