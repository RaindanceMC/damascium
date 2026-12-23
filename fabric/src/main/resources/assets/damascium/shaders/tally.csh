// Turns the number of quads pick.csh has listed into draws.
layout(local_size_x = 32) in;

#include "frame.glsl"

#ifndef VULKAN
uniform int Chunks;
#endif

void main() {
	uint kind = gl_GlobalInvocationID.x % uint(2 * LAYERS);
	uint layer = kind >> 1;
	bool fresh = (kind & 1u) != 0u;
	uint chunk = gl_GlobalInvocationID.x / uint(2 * LAYERS);
	if (chunk >= uint(Chunks)) {
		return;
	}
	uint quads = min(max(totals[fresh ? 3u + layer : layer].count, chunk * CHUNK) - chunk * CHUNK, CHUNK);
	if (!fresh) {
		draws[2u * layer * uint(Chunks) + chunk].count = quads * 6u;
	} else {
		// New ones fill the layer from its end. Chunks are drawn from the last to the first, each from its first filled place,
		// so the list is still drawn in ascending order
		uint draw = (2u * layer + 2u) * uint(Chunks) - 1u - chunk;
		draws[draw].count = quads * 6u;
		draws[draw].first = (CHUNK - quads) * 6u;
	}
}
