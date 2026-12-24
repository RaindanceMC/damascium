// What cull.csh, pick.csh and tally.csh share: the layers, and the counters with which one step tells the next how much there is to do
#ifndef VULKAN
// Opaque ones, and those that blend. As in Layer
const int LAYERS = 3;
const int BLENDS = 2;
#endif

// Groups of work beside each other. Many graphics cards take 65535 at most
#ifndef ROW
#define ROW 32768u
#endif

// Quads per draw, as in QuadLists
#ifndef CHUNK
#define CHUNK 65536u
#endif

// All groups want the same few counters at once. In one cache line they would wait for each other, and so would everybody who
// reads something next to them
struct Counter {
	uint count;
	uint apart[31];
};

// What the steps of a frame hand on to each other. ComputeRenderer writes a fresh copy before every frame
struct Command {
	uint count, instances, first;
	int baseVertex;
	uint section;
};

layout(std430, binding = 4) buffer Frame {
	uint groupsX, groupsY, groupsZ; // to work through all entries
	uint entries;
	uint apart[28];
	Counter totals[6]; // quads per layer that were drawn already, then those that are new
	Command draws[]; // per layer CHUNKS draws for the former, then CHUNKS for the latter
};
