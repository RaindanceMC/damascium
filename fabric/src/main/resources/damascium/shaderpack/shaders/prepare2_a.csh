#version 430 compatibility
// Tells the next one how much there is to do
#include "/lib/common.glsl"
#include "/lib/torch.glsl"
#include "/lib/voxels.glsl"
#include "/lib/waking.glsl"

layout(local_size_x = 1) in;
const ivec3 workGroups = ivec3(1, 1, 1);

void main() {
	groups = uvec4(min(waiting, MOST_AWAKE), 1u, 1u, 0u);
	waiting = 0u;
}
