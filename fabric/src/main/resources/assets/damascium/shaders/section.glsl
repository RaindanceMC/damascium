// What ComputeRenderer.describe writes down about a section
struct Section {
	int x, y, z;
	uint low, high; // bounds in 1/4 block, 8 bits per axis, shifted by 8 blocks
	uint base;
	uint counts[(LAYERS * 7 + BLENDS + 1) / 2]; // two per word: opaque layers with seven sides each, then those that blend
	uint leaks; // sides of the solid layer that have faces of something else than closed blocks
};

// Where such a bound is, for a section that begins at origin
vec3 unpackBound(vec3 origin, uint bound) {
	return origin + vec3(bound & 0xFFu, (bound >> 8) & 0xFFu, (bound >> 16) & 0xFFu) / 4.0 - 8.0;
}
