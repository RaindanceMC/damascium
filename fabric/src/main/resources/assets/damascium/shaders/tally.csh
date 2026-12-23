// Turns the number of quads pick.csh has listed into draws.
layout(local_size_x = 32) in;

#include "frame.glsl"

#ifndef VULKAN
uniform int Chunks;
#endif

void main() {
	uint kind = gl_GlobalInvocationID.x % 6u;
	uint chunk = gl_GlobalInvocationID.x / 6u;
	if (chunk >= uint(Chunks)) {
		return;
	}
	uint quads = min(max(totals[kind].count, chunk * CHUNK) - chunk * CHUNK, CHUNK);
	if (kind < 3u) {
		draws[2u * kind * uint(Chunks) + chunk].count = quads * 6u;
	} else {
		// New ones fill the layer from its end. Chunks are drawn from the last to the first, each from its first filled place,
		// so the list is still drawn in ascending order
		uint draw = (2u * (kind - 3u) + 2u) * uint(Chunks) - 1u - chunk;
		draws[draw].count = quads * 6u;
		draws[draw].first = (CHUNK - quads) * 6u;
	}
}
