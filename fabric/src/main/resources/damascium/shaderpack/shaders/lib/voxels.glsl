// The blocks around the player as a volume, and the light that moves through it. A place in the world always has the same place in the volume,
// which begins anew behind its end, so nothing has to move along with the player.
//
// voxels  what a block is, see below
// glow    the light in the middle of each block
// wakes   1 for each brick of 8 blocks along each side in which something has changed
//
// Our mod writes voxels and wakes, and only where something is new. Everywhere else the shadow program writes all blocks in each picture, and
// the bricks are looked at in turn
const ivec3 VOLUME = ivec3(LIGHT_REACH * 2, min(LIGHT_REACH * 2, 256), LIGHT_REACH * 2);
const ivec3 BRICKS = VOLUME / 8;

const uint AIR_VOXEL = 0u;
const uint WALL_VOXEL = 1u;
const uint PART_VOXEL = 2u;
const uint CLEAR_VOXEL = 3u;
const uint WATER_VOXEL = 4u;
const uint LEAVES_VOXEL = 5u;
// From here on it is a number of block.properties, a color in hundreds and a material. The three bits above say how bright it is
const uint NAMED_VOXEL = 100u;
const uint NAME_BITS = 0xFFFu;
// With this bit the rest is the color of a light, 5 bits for each of red, green and blue
const uint LIGHT_VOXEL = 0x8000u;

uniform ivec3 cameraPositionInt;
uniform vec3 cameraPositionFract;

// The colors that light can have, by the hundreds in block.properties and item.properties. The first is that of a torch
const vec3 TORCH_HUE = TORCH / max(TORCH.r, max(TORCH.g, TORCH.b));
const vec3 LIGHTS[18] = vec3[18](vec3(1.0), TORCH_HUE,
	vec3(0.12, 0.66, 1.00), // soul fire
	vec3(1.00, 0.08, 0.03), // redstone
	vec3(0.58, 0.20, 1.00), // portals, crying obsidian
	vec3(0.42, 0.86, 1.00), // sea lanterns
	vec3(1.00, 0.70, 0.30), // glowstone
	vec3(1.00, 0.46, 0.14), // shroomlight
	vec3(1.00, 0.82, 0.36), // froglights: ochre
	vec3(0.44, 1.00, 0.46), // verdant
	vec3(1.00, 0.52, 0.86), // pearlescent
	vec3(0.90, 0.86, 1.00), // end rods, beacons
	vec3(1.00, 0.56, 0.10), // glow berries
	vec3(0.36, 0.86, 0.70), // glow lichen
	vec3(1.00, 0.58, 0.26), // copper bulbs
	vec3(1.00, 0.34, 0.06), // lava
	vec3(1.00, 0.24, 0.05), // magma
	vec3(0.66, 0.42, 1.00)); // amethyst
// Of glass and candles, from hundred 20 on in the order of the game
const vec3 DYES[16] = vec3[16](vec3(0.95, 0.95, 0.95), vec3(1.00, 0.48, 0.10), vec3(0.90, 0.25, 0.85), vec3(0.30, 0.65, 1.00),
	vec3(1.00, 0.85, 0.18), vec3(0.45, 0.95, 0.12), vec3(1.00, 0.50, 0.66), vec3(0.30, 0.32, 0.35), vec3(0.62, 0.62, 0.60),
	vec3(0.10, 0.70, 0.75), vec3(0.55, 0.16, 0.90), vec3(0.16, 0.22, 1.00), vec3(0.62, 0.36, 0.18), vec3(0.30, 0.60, 0.08),
	vec3(1.00, 0.10, 0.07), vec3(0.08, 0.08, 0.10));

vec3 hueOf(uint hundreds) {
	return hundreds >= 20u ? DYES[min(hundreds - 20u, 15u)] : LIGHTS[min(hundreds, 17u)];
}

ivec3 inVolume(ivec3 block) {
	return ivec3(uvec3(block + VOLUME * 300000) % uvec3(VOLUME));
}

// The first block of the volume. Like the mod does it, in steps of 16
ivec3 volumeStart() {
	return (cameraPositionInt + ivec3(8) >> 4 << 4) - VOLUME / 2;
}
