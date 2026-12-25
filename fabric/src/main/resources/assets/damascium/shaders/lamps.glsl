// Light of what is carried around: torches in hands, burning mobs. See Lamps.java
uniform int LampCount;
uniform vec4 Lamps[32]; // where from the camera, and how bright, 15 at most

// Like the light of a block, one step darker with every block
float lampLight(vec3 from) {
	float most = 0.0;
	for (int i = 0; i < LampCount; i++) {
		most = max(most, Lamps[i].w - distance(Lamps[i].xyz, from));
	}
	return most;
}
