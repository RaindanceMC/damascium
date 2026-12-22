// Counts the pixels in which picture A differs from picture B in any bit
layout(local_size_x = 8, local_size_y = 8) in;
uniform sampler2D ColorA;
uniform sampler2D ColorB;
uniform sampler2D DepthA;
uniform sampler2D DepthB;
layout(std430, binding = 0) buffer Result {
	uint missing; // something nearer is in B only
	uint extra; // something nearer is in A only
	uint ties; // the same depth, another color
	uint place; // of one missing or extra pixel, x + 65536 y
	uint tie;
	float ours;
	float full;
};

void main() {
	ivec2 at = ivec2(gl_GlobalInvocationID.xy);
	if (any(greaterThanEqual(at, textureSize(DepthA, 0)))) {
		return;
	}
	float a = texelFetch(DepthA, at, 0).r;
	float b = texelFetch(DepthB, at, 0).r;
	if (a != b) {
		if (a > b) {
			atomicAdd(missing, 1u);
		} else {
			atomicAdd(extra, 1u);
		}
		place = uint(at.x) | uint(at.y) << 16;
		ours = a;
		full = b;
	} else if (texelFetch(ColorA, at, 0) != texelFetch(ColorB, at, 0)) {
		if (atomicAdd(ties, 1u) == 0u) {
			tie = uint(at.x) | uint(at.y) << 16;
		}
	}
}
