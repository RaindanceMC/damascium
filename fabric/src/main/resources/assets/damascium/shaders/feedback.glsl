// What a shader pack does to the corners of the terrain, as told by the corners themselves. See docs/PROOF.md, lemmas 8 and 41
struct DamasciumCorner { uvec4 before, after; }; // each a place as floats and the name of the quad
layout(std430, binding = 14) buffer DamasciumMoved {
	uint damascium_moved[4], damascium_shown[4], damascium_cut, damascium_apart[3]; // the first two by layer
	DamasciumCorner damascium_turned[]; // as FaceTilt reads them
};
#ifndef DAMASCIUM_SHADOW
uniform mat4 damascium_Straight; // from x, y and w of gl_Position to where the corner is
uniform vec2 damascium_Reported; // how far a corner has to move to say so: blocks, and blocks per block of distance
uniform int damascium_Layer;
#endif
#ifdef DAMASCIUM_LISTED
const uint damascium_spacing = 8191u; // as in FaceTilt
const uint damascium_places = 256u;
uniform int damascium_Turn; // which quads write down what becomes of them
#endif

void damascium_outputs() {
	if (damascium_gone) {
		gl_Position = vec4(0.0, 0.0, 0.0, 1.0);
		return;
	}
#ifndef DAMASCIUM_SHADOW
	if (gl_Position.w > 0.0) {
		vec3 now = (damascium_Straight * vec4(gl_Position.xyw, 1.0)).xyz;
		vec3 way = abs(now - damascium_from);
		float moved = max(max(way.x, way.y), way.z) - damascium_Reported.y * gl_Position.w;
		if (moved > damascium_Reported.x) {
			atomicMax(damascium_moved[damascium_Layer], uint(min(moved, 1000.0) * 1024.0) + 1u);
		}
		if ((gl_VertexID & 4095) == 0) {
			damascium_shown[damascium_Layer] = 1u;
		}
#ifdef DAMASCIUM_LISTED
		if (damascium_quad % damascium_spacing == uint(damascium_Turn)) {
			uint place = damascium_quad / damascium_spacing % damascium_places * 4u + uint(gl_VertexID & 3);
			uint name = damascium_quad << 2 | uint(damascium_Layer) + 1u;
			damascium_turned[place] = DamasciumCorner(uvec4(floatBitsToUint(damascium_from), name), uvec4(floatBitsToUint(now), name));
		}
#endif
	}
#else
	// Almost closer to the light than the map begins
	if (gl_Position.z < -0.9 * gl_Position.w) {
		damascium_cut = 1u;
	}
#endif
}
