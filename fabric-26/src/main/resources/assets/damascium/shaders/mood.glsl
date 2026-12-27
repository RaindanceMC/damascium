// The numbers of the atmosphere, the same for everything in a picture. Mood.java writes them in this order

layout(std140) uniform Atmosphere {
	mat4 FromWorld; // turns directions into those of the camera
	vec3 SunAt; // or the moon
	float LampsHide; // by night the light of a torch is brighter than that of the sky
	vec3 SunColor; // what its light adds
	float CloudDark; // how dark the shadow of a cloud is
	vec3 ShadeColor; // what is left without it
	float Mirror; // how much of the sky water shows
	vec4 Glow; // the color of the air in front of the sun, and how much of it there is per block
	vec3 Shine; // the same in the sky itself
	float Dark; // 0 while there is no picture of the night
	vec4 CloudAt; // where the camera is on the map of the clouds, how much of it a block is, and how high above the camera they are
	vec4 WindPhase; // how far on the gusts, the plants, their tips and the leaves are, in radians
	vec2 CloudSlope; // how far the light goes to the side for each block that it comes down
	vec2 WindReach; // by how many blocks the top of a plant goes to the side at most, and a leaf anywhere
	vec3 SkyAbove;
	float SeaGlow; // how much of the sea glows at night
	vec3 GlintColor; // of the sun in water
	int LampCount;
	vec4 NearWave0; // for three sizes where the camera is in them, how many steps a block is, and how steep they are
	vec4 NearWave1;
	vec4 NearWave2;
	vec2 WaterTexel; // the middle of the texture of still water
	ivec2 KindsSize;
	vec3 Tint; // of everything under the sky
	float Sunlight; // how much of that the player wants
	float SkyByTorch; // how much of the sky a torch hides, and the other way around
	float TorchUnderSky;
	int StirredCount;
	int Turn; // counts pictures
	float Seconds;
	float Tonight; // stays the same for a night
	float Aurora; // how strong northern lights are
	float Day; // how much daylight there is around the player
	float Bloom;
	float Vividness;
	vec4 Lamps[32]; // what gives light: where from the camera, and how bright, 15 at most
	vec4 Stirred[24]; // where something has stirred the sea, and how much light is left there
};
