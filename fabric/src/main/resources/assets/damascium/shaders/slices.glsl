// The directions around the camera in slices, and between which slopes terrain reaches the place where it ends. As in NearEdge
const int SLICES = 128;
const float PER_TURN = float(SLICES) / 6.2831853;
const float STEPS = 1024.0; // in which slopes are counted

layout(std430, binding = 2) buffer Slices {
	int lowest[SLICES];
	int highest[SLICES];
};
