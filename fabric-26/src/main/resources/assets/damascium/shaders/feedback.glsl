// What a shader pack does to the corners of the terrain, as told by the corners themselves. See docs/PROOF.md, lemmas 8 and 41
struct DamasciumCorner { uvec4 before, after; }; // each a place as floats and the name of the quad
const uint damascium_layers = 2u; // those that hide what is behind them
const uint damascium_places = 64u; // of each layer, as in FaceTilt
const uint damascium_kinds = 16u;
layout(std430, binding = 16) buffer DamasciumMoved {
	uint damascium_moved[4], damascium_shown[4]; // by layer
	DamasciumCorner damascium_turned[4u * damascium_layers * damascium_places]; // as FaceTilt reads them
	uint damascium_asked[damascium_layers * damascium_places]; // the ticket of the quad that wants to write there
};
uniform mat4 damascium_Straight; // from x, y and w of gl_Position to where the corner is
uniform vec2 damascium_Reported; // how far a corner has to move to say so: blocks, and blocks per block of distance
uniform int damascium_Asked; // one more than the layer, 0 if nobody wants to know
uniform ivec2 damascium_Turn; // counts how often quads have asked for places, and the pictures
// Whoever is moved by less stands still, in blocks. More may come from rounding, for each block of distance
const float damascium_still = 1.0 / 512.0;
const float damascium_rounding = 4e-6;

// Whoever was moved asks for a place. In the next picture all corners of the quad that got it write down there what becomes of them. The
// highest ticket wins, and each turn has others
void damascium_write(uint layer, uint quad, vec3 from, vec3 now, float farthest) {
	uint turn = uint(damascium_Turn.x);
	if (layer >= damascium_layers || quad / damascium_places % damascium_kinds != turn % damascium_kinds) {
		return;
	}
	uint place = layer * damascium_places + quad % damascium_places;
	uint ticket = (quad + 1u) * (2u * turn + 2654435761u); // never 0, and nobody has the same one
	uint highest = damascium_asked[place];
	if (highest == ticket) {
		uint name = uint(damascium_Turn.y) << 29 | quad << 2 | layer + 1u;
		damascium_turned[place * 4u + uint(gl_VertexID & 3)] =
			DamasciumCorner(uvec4(floatBitsToUint(from), name), uvec4(floatBitsToUint(now), name));
	} else if (ticket > highest && farthest > damascium_still + damascium_rounding * gl_Position.w) {
		atomicMax(damascium_asked[place], ticket);
	}
}

void damascium_report(vec3 from, uint quad) {
	if (damascium_Asked == 0 || gl_Position.w <= 0.0) {
		return;
	}
	uint layer = uint(damascium_Asked - 1);
	vec3 now = (damascium_Straight * vec4(gl_Position.xyw, 1.0)).xyz;
	vec3 way = abs(now - from);
	float farthest = max(max(way.x, way.y), way.z);
	float moved = farthest - damascium_Reported.y * gl_Position.w;
	if (moved > damascium_Reported.x) {
		atomicMax(damascium_moved[layer], uint(min(moved, 1000.0) * 1024.0) + 1u);
	}
	if ((gl_VertexID & 4095) == 0) {
		damascium_shown[layer] = 1u;
	}
	damascium_write(layer, quad, from, now, farthest);
}
