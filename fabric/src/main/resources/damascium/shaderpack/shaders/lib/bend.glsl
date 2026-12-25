// The shadow map has more pixels for what is close to the player. The shadow programs and those that look into it bend it alike
const float shadowDistanceRenderMul = 1.0;
const float entityShadowDistanceMul = 0.35;
const float shadowIntervalSize = 2.0;
const bool shadowHardwareFiltering = true;

const float BENT = 0.88;
const float FLATTER = 0.3; // Along the light, so that high towers fit

float bendAt(vec2 at) {
	return length(at) * BENT + (1.0 - BENT);
}
