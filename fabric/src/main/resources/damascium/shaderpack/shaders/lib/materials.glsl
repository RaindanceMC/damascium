// The last two digits of the numbers of block.properties, and what a surface is made of. They share a number of 8 bits in the second color buffer
const int PLANT = 1; // stands on the ground
const int PLANT_TOP = 2; // upper half of a tall one
const int LEAVES = 3;
const int HANGING = 4; // vines and the like
const int WATER = 5;
const int FALLING_WATER = 105; // the whole number
const int GLASS = 6;
const int GLOWING = 10; // all of it
const int GLOWING_SPOTS = 11; // only what is bright, like the flame of a torch
const int LAVA = 12;
const int FIRE = 13;
const int ORE = 14;
const int METAL = 20;
const int POLISHED = 21;
const int ICE = 22;
const int GEM = 23;
const int SNOW = 24;
// They only fill a part of their place, which makes no difference to anything but the volume of lib/voxels.glsl
const int METAL_PART = 25;
const int POLISHED_PART = 26;

int materialOf(float number) {
	int material = int(number + 0.5) % 100;
	return material == METAL_PART ? METAL : material == POLISHED_PART ? POLISHED : material;
}

// Not blocks
const int HAND = 30;
const int CREATURE = 31;
const int UNLIT = 32; // already has its light
const int WRITTEN = 33; // the screen shall show it as the game wants it

// Little light finds its way down between the blades of grass
float bladeShade(bool isTop) {
	return 1.0 + (isTop ? 0.15 : -0.42) * BLADE_SHADE / 100.0;
}

bool shines(int material) {
	return material >= GLOWING && material <= FIRE;
}
