// What a shader pack does to the corners of the terrain, as told by the corners themselves. See docs/PROOF.md, lemmas 8 and 41
#include "shift.glsl"
struct DamasciumCorner { uvec4 before, after; }; // each a place as floats and the name of the quad
layout(std430, binding = 14) buffer DamasciumMoved {
	ivec4 damascium_found; // as in shift.glsl
	uint damascium_moved[4], damascium_shown[4], damascium_cut, damascium_apart[3]; // the two of four by layer
	DamasciumCorner damascium_turned[]; // as FaceTilt reads them
};
#ifndef DAMASCIUM_SHADOW
uniform mat4 damascium_Straight; // from x, y and w of gl_Position to where the corner is
// How far a corner has to move to say so: blocks, and blocks per block of distance if the shift is known and if it is not
uniform vec3 damascium_Reported;
uniform int damascium_Layer;
#endif
#ifdef DAMASCIUM_LISTED
const uint damascium_spacing = 8191u; // as in FaceTilt
const uint damascium_places = 256u;
uniform int damascium_Turn; // which quads write down what becomes of them
uniform mat4 damascium_Unmoved; // where the picture has a place if nobody shifts it

void damascium_probe() {
	vec3 before = (damascium_Unmoved * vec4(damascium_from, 1.0)).xyw;
	bool isInFront = gl_Position.w > 0.0;
	vec2 units = (gl_Position.xy / gl_Position.w - before.xy / before.z) / damascium_perUnit;
	// Nobody agrees with both ends
	ivec2 low = isInFront ? ivec2(round(clamp(units, -1e8, 1e8))) : ivec2(-1000000000);
	ivec2 high = isInFront ? low : ivec2(1000000000);
	atomicMin(damascium_found.x, low.x);
	atomicMin(damascium_found.y, low.y);
	atomicMax(damascium_found.z, high.x);
	atomicMax(damascium_found.w, high.y);
}
#endif

void damascium_outputs() {
#ifdef DAMASCIUM_LISTED
	if (damascium_Probing) {
		damascium_probe();
		return;
	}
#endif
	if (damascium_gone) {
		gl_Position = vec4(0.0, 0.0, 0.0, 1.0);
		return;
	}
#ifndef DAMASCIUM_SHADOW
	if (gl_Position.w > 0.0) {
		vec2 shift = damascium_shift(damascium_found);
		vec3 now = (damascium_Straight * vec4(gl_Position.xy - shift * gl_Position.w, gl_Position.w, 1.0)).xyz;
		vec3 way = abs(now - damascium_from);
		float ofPicture = damascium_isShift(damascium_found) ? damascium_Reported.y : damascium_Reported.z;
		float moved = max(max(way.x, way.y), way.z) - ofPicture * gl_Position.w;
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
