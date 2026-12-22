#ifndef VULKAN
// Opaque ones, and those that blend. As in Layer
const int LAYERS = 3;
const int BLENDS = 2;
#endif

// What the steps of a frame hand on to each other. Gpu writes a fresh copy before every frame.
struct Command {
	uint count, instances, first;
	int baseVertex;
	uint section;
};

layout(std430, binding = 4) buffer Frame {
	uint groupsX, groupsY, groupsZ; // to work through all entries
	uint entries;
	uint totals[6]; // quads per layer that were drawn already, then those that are new
	uint spare0, spare1;
	Command draws[]; // per layer CHUNKS draws for the former, then CHUNKS for the latter
};
