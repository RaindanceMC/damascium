// The shadow map has more pixels for what is close to the player. The shadow programs and those that look into it bend it alike
const int shadowMapResolution = 2048; // [1024 1536 2048 3072 4096 8192]
const float shadowDistance = 128.0; // [64.0 96.0 128.0 160.0 192.0 256.0 384.0 512.0]
const float shadowDistanceRenderMul = 1.0;
const float entityShadowDistanceMul = 0.35;
const float shadowIntervalSize = 2.0;
const bool shadowHardwareFiltering = true;

const float BENT = 0.88;
const float FLATTER = 0.3; // Along the light, so that high towers fit

float bendAt(vec2 at) {
	return length(at) * BENT + (1.0 - BENT);
}
