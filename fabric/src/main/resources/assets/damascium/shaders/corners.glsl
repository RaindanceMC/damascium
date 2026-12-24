// The corners of all quads, four in a row for each, as Quads.corner writes them
#ifdef TEXELS
uniform usamplerBuffer Corners;
#define CORNER(i) texelFetch(Corners, int(i))
#else
layout(std430, binding = 0) readonly buffer Corners { uvec4 corners[]; };
#ifdef PAGES
// A shader sees only so much of a buffer at once. PAGE is how many corners that is, all four of a quad are in the same one
layout(std430, binding = 4) readonly buffer Corners1 { uvec4 corners1[]; };
layout(std430, binding = 5) readonly buffer Corners2 { uvec4 corners2[]; };
layout(std430, binding = 6) readonly buffer Corners3 { uvec4 corners3[]; };
#if PAGES > 4
layout(std430, binding = 7) readonly buffer Corners4 { uvec4 corners4[]; };
layout(std430, binding = 8) readonly buffer Corners5 { uvec4 corners5[]; };
layout(std430, binding = 9) readonly buffer Corners6 { uvec4 corners6[]; };
layout(std430, binding = 10) readonly buffer Corners7 { uvec4 corners7[]; };
#endif
uvec4 CORNER(uint i) {
	uint at = i % PAGE;
	switch (i / PAGE) {
		case 1u: return corners1[at];
		case 2u: return corners2[at];
		case 3u: return corners3[at];
#if PAGES > 4
		case 4u: return corners4[at];
		case 5u: return corners5[at];
		case 6u: return corners6[at];
		case 7u: return corners7[at];
#endif
		default: return corners[at];
	}
}
#else
#define CORNER(i) corners[i]
#endif
#endif
