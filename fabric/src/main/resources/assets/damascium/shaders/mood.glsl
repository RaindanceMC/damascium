// The numbers of the atmosphere, see Mood.java

// Where the sun or the moon is, what its light adds, and what is left without it
uniform vec3 SunAt;
uniform vec3 SunColor;
uniform vec3 ShadeColor;
// By night the light of a torch is brighter than that of the sky
uniform float LampsHide;
// The color of the air in front of the sun, and how much of it there is per block
uniform vec4 Glow;
// The same in the sky itself
uniform vec3 Shine;

// How dark the shadow of a cloud is
uniform float CloudDark;
// Where the camera is on the map of the clouds, how much of it a block is, and how high the clouds are above the camera
uniform vec4 CloudAt;
// How far the light goes to the side for each block that it comes down
uniform vec2 CloudSlope;

// How far on the gusts, the plants, their tips and the leaves are, in radians
uniform vec4 WindPhase;
// By how many blocks the top of a plant goes to the side at most, and a leaf anywhere
uniform vec2 WindReach;

// What gives light: where from the camera, and how bright, 15 at most
uniform int LampCount;
uniform vec4 Lamps[32];

// What water shows of the sky, how much of that, and the color of the sun in there
uniform vec3 SkyAbove;
uniform float Mirror;
uniform vec3 GlintColor;
// The middle of the texture of still water
uniform vec2 WaterTexel;
// Three sizes of waves: where the camera is in them, how many steps a block is, and how steep they are
uniform vec4 NearWave0;
uniform vec4 NearWave1;
uniform vec4 NearWave2;
// The sea at night: how much of it glows, and where something has stirred it, with how much light is left there
uniform float SeaGlow;
uniform int StirredCount;
uniform vec4 Stirred[24];
// How dark it is, 0 while there is no picture of the night
uniform float Dark;
