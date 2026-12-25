// Torches and other lights throw shadows. For each brick of the volume up to 8 of them are known, by their place in it. One that matters is
// picked by chance, and a ray looks whether it can be seen
uniform usampler3D lampsAround;

const float LAMP_REACH = 8.0; // further away light has no shadow

// How bright and in which color a light is
vec3 lampOf(uint kind, out bool isWhole) {
	isWhole = false;
	if ((kind & LIGHT_VOXEL) != 0u) {
		isWhole = true;
		vec3 color = vec3(uvec3(kind >> 10, kind >> 5, kind) & 31u) / 31.0;
		return color * color;
	}
	uint name = kind & NAME_BITS;
	int material = int(name % 100u);
	isWhole = material == GLOWING || material == LAVA;
	return hueOf(name / 100u) * square(float((kind >> 12) + 1u) / 8.0);
}

vec3 lightOfLamps(vec3 from, vec3 normal, vec3 spread) {
	ivec3 brick = ivec3(floor(from)) >> 3;
	float chosen = 0.0;
	float all = 0.0;
	vec3 color = vec3(0.0);
	vec3 place = vec3(0.0);
	bool isWhole = false;
	float chance = spread.z;
	for (int i = 0; i < 27; i++) {
		ivec3 at = brick + ivec3(i % 3, i / 3 % 3, i / 9) - 1;
		if (any(lessThan(at, ivec3(0))) || any(greaterThanEqual(at, BRICKS))) {
			continue;
		}
		uvec4 found = texelFetch(lampsAround, slotOf(at * 8) / 8, 0);
		if (found == uvec4(0u)) {
			continue;
		}
		for (int j = 0; j < 8; j++) {
			uint one = found[j >> 1] >> (j & 1) * 16 & 0xFFFFu;
			if (one == 0u) {
				continue;
			}
			ivec3 block = at * 8 + ivec3(one & 7u, one >> 3 & 7u, one >> 6 & 7u);
			vec3 middle = vec3(block) + 0.5;
			vec3 way = middle - from;
			vec3 far_ = abs(way);
			float away = length(way);
			float facing = dot(way, normal) / away;
			bool whole;
			vec3 light = lampOf(texelFetch(blocksAround, slotOf(block), 0).r, whole);
			float bright = max(light.r, max(light.g, light.b));
			float level = saturate((15.0 * sqrt(bright) - away + (whole ? 0.5 : 0.0)) / 15.0);
			float weight = torchLight(level) * smoothstep(-0.05, 0.6, facing + (whole ? 0.25 / away : 0.0));
			weight *= 1.0 - smoothstep(LAMP_REACH * 0.6, LAMP_REACH, max(far_.x, max(far_.y, far_.z)));
			if (weight <= 0.0) {
				continue;
			}
			all += weight;
			float share = weight / all;
			if (chance < share) {
				chance /= share;
				chosen = weight;
				color = light / bright;
				place = middle;
				isWhole = whole;
			} else {
				chance = (chance - share) / (1.0 - share);
			}
		}
	}
	if (all <= 0.0) {
		return vec3(0.0);
	}
	vec3 target = place + (vec3(spread.xy, fract(spread.x * 7.31 + spread.y * 3.17)) - 0.5) * (isWhole ? 0.96 : 0.30);
	vec3 way = target - from;
	float away = length(way);
	Hit hit;
	bool isHidden = follow(from, way / away, away - 0.02, THROUGH_GLASS | THROUGH_WATER, hit) && hit.block != ivec3(floor(place));
	return isHidden ? vec3(0.0) : asTorch(color) * all * hit.through;
}
