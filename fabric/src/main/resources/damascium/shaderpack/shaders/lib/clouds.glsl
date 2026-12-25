uniform sampler2D clouds;
uniform sampler2D blocks;

const float CLOUD_LOW = float(CLOUD_HEIGHT);
const float CLOUD_THICK = 56.0 * float(CLOUD_THICKNESS) / 100.0;
const float CLOUD_SIZE = 1.0 / (21.0 * float(CLOUD_WIDTH));

float cloudWind(float time) {
	return time * 0.0011 * CLOUD_SPEED / 100.0;
}

// How thick the clouds are at a place in the world, before anything is taken away from their edges
float cloudCover(vec2 at, float time, float rain) {
	float cover = textureLod(clouds, at * CLOUD_SIZE + vec2(cloudWind(time), 0.0), 1.5).r;
	return cover - mix(1.0 - 0.44 * CLOUD_AMOUNT / 100.0, 0.18, rain);
}

// Clouds made of blocks. The texture knows how far it is to their edges, so a ray gets to them in a few steps
const float BLOCK = 0.14 * float(CLOUD_WIDTH);
const float BLOCK_HIGH = 0.085 * float(CLOUD_THICKNESS);
const float BLOCK_ROUND = 2.4;

// How many meters it is to the edge of a cloud, seen from above. Below 0 outside
float insideBlocks(vec2 at, float time) {
	float edge = textureLod(blocks, (at / BLOCK + vec2(time * 0.05 * CLOUD_SPEED / 100.0, 0.0)) / 128.0, 0.0).r;
	return (edge * 4.0 - 2.0 + (CLOUD_AMOUNT - 100.0) * 0.009 - 0.10) * BLOCK;
}

// The same for all three sides, above 0 outside
float toBlocks(vec3 at, float time) {
	vec2 out_ = vec2(-insideBlocks(at.xz, time), abs(at.y - CLOUD_LOW - 0.5 * BLOCK_HIGH) - 0.5 * BLOCK_HIGH) + BLOCK_ROUND;
	return length(max(out_, 0.0)) + min(max(out_.x, out_.y), 0.0) - BLOCK_ROUND;
}

#if CLOUD_STYLE == 0
const float CLOUD_HIGH = BLOCK_HIGH;
#else
const float CLOUD_HIGH = CLOUD_THICK;
#endif

// How far away the clouds begin, below 0 if there are none in this direction
float cloudsAfter(vec3 direction, float eye) {
	float low = CLOUD_LOW - eye;
	float high = low + CLOUD_HIGH;
	return low <= 0.0 && high >= 0.0 ? 0.0 : (low > 0.0 ? low : high) / direction.y;
}

// How much of the sun they let through on its way to this place
float cloudShadow(vec3 world, vec3 light, float time, float rain) {
#if CLOUDS == 0
#undef CLOUD_SHADOWS
#endif
#ifdef CLOUD_SHADOWS
	vec2 above = world.xz + light.xz / max(light.y, 0.08) * (CLOUD_LOW + 0.4 * CLOUD_THICK - world.y);
#if CLOUD_STYLE == 0
	float shade = smoothstep(-2.0, 5.0, insideBlocks(above, time)) * smoothstep(0.03, 0.2, light.y);
#else
	float shade = smoothstep(0.0, 0.16, cloudCover(above, time, rain)) * smoothstep(0.03, 0.2, light.y);
#endif
	return world.y > CLOUD_LOW + CLOUD_HIGH ? 1.0 : 1.0 - 0.72 * CLOUD_SHADE / 100.0 * shade * (1.0 - rain);
#else
	return 1.0;
#endif
}
