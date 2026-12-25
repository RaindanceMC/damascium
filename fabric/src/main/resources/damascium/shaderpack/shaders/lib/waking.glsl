// The bricks of the volume and which of them are awake, see prepare.csh
struct Brick {
	int place;
	uint awake; // these bits
	uint rays; // that each side in it has sent, see prepare3.csh
};

layout(std430, binding = 0) buffer Waking {
	uvec4 groups;
	uint waiting;
	uint list[1024];
	Brick bricks[];
};

// It stays on the list until it was really its turn, some drivers read the number of groups too early
const uint WOKEN = 1u;
const uint LISTED = 2u;
const uint EMPTY = 4u; // what is in the images belongs to another place

const uint MOST_AWAKE = 1024u;
const uint NEW_BRICK = 0x80000000u;

int brickIndex(ivec3 slot) {
	return (slot.z * BRICKS.y + slot.y) * BRICKS.x + slot.x;
}
