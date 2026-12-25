// A bolt lights up the land around it, and the air and the clouds that it goes through
uniform vec4 lightningBoltPosition;

const vec3 BOLT = vec3(0.62, 0.74, 1.0) * float(LIGHTNING) / 100.0;

bool isStruck() {
	return lightningBoltPosition.w > 0.5;
}

// What of it arrives at a surface. It is as high as the sky, so most comes from above
vec3 boltLight(vec3 scene, vec3 normal, float open) {
	vec3 way = lightningBoltPosition.xyz - scene;
	way.y = max(way.y, 0.0) + 14.0;
	float there = length(way);
	return BOLT * open * (0.25 + 0.75 * max(dot(normal, way) / there, 0.0)) * 110.0 / (there + 14.0) * exp(-there / 260.0);
}

// What the air sends to the eye, up to the first thing that is in the way
vec3 boltAir(vec3 direction, float away) {
	vec2 to = lightningBoltPosition.xz;
	float along = clamp(dot(to, direction.xz) / max(dot(direction.xz, direction.xz), 1e-4), 0.0, away);
	float beside = length(to - direction.xz * along);
	return BOLT * 0.35 * exp(-beside / 45.0 - along / 400.0) * (1.0 - exp(-away / 60.0));
}
