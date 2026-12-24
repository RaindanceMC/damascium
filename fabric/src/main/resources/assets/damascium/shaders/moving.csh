// One group writes one tile, see TexturePatches and docs/PROOF.md, lemma 18
layout(local_size_x = 8, local_size_y = 8) in;
layout(rgba8, binding = 0) writeonly uniform image2D Level0;
layout(rgba8, binding = 1) writeonly uniform image2D Level1;
layout(rgba8, binding = 2) writeonly uniform image2D Level2;
layout(rgba8, binding = 3) writeonly uniform image2D Level3;
layout(rgba8, binding = 4) writeonly uniform image2D Level4;
layout(std430, binding = 0) readonly restrict buffer Tiles {
	uvec4 tiles[];
};
layout(std430, binding = 1) readonly restrict buffer Pixels {
	uint pixels[];
};

void main() {
	uvec4 tile = tiles[gl_WorkGroupID.x];
	uvec2 at = gl_LocalInvocationID.xy;
	if (at.x >= (tile.y >> 8 & 15u) || at.y >= (tile.y >> 12 & 15u)) {
		return;
	}
	vec4 color = unpackUnorm4x8(pixels[tile.z + at.y * tile.w + at.x]);
	ivec2 to = ivec2(uvec2(tile.x & 0xFFFFu, tile.x >> 16) + at);
	switch (tile.y & 7u) {
		case 0u: imageStore(Level0, to, color); break;
		case 1u: imageStore(Level1, to, color); break;
		case 2u: imageStore(Level2, to, color); break;
		case 3u: imageStore(Level3, to, color); break;
		case 4u: imageStore(Level4, to, color); break;
	}
}
