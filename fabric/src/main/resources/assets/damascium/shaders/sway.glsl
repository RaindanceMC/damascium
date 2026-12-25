// Lets plants bend in the wind and leaves tremble. See docs/proof/atmosphere.md, lemma 1. The same waves as in Swaying.java
// What moves, one number for each piece of the atlas, see SpriteKinds
uniform usampler2D Kinds;
// How far on the gusts, the plants, their tips and the leaves are, in radians
uniform vec4 WindPhase;
// By how many blocks the top of a plant goes to the side at most, and a leaf anywhere
uniform vec2 WindReach;

const uint PLANT = 1u;
const uint UPPER_HALF = 2u;
const uint LEAVES = 3u;
// Waves begin again after 1024 blocks, so nothing has to know a large coordinate
const float PER_BLOCK = 6.283185307 / 1024.0;

float gust(vec2 at) {
	return 0.7 + 0.3 * sin(dot(at, vec2(14.0, 9.0)) * PER_BLOCK + WindPhase.x);
}

vec2 bent(vec2 at) {
	float swing = sin(dot(at, vec2(91.0, 67.0)) * PER_BLOCK + WindPhase.y);
	float flutter = sin(dot(at, vec2(-157.0, 211.0)) * PER_BLOCK + WindPhase.z);
	return gust(at) * ((0.35 + 0.65 * swing) * vec2(0.8, 0.6) + 0.25 * flutter * vec2(-0.6, 0.8));
}

vec3 trembling(vec3 at) {
	return 0.5 * gust(at.xz) * vec3(sin(dot(at, vec3(171.0, 133.0, 97.0)) * PER_BLOCK + WindPhase.w),
		0.6 * sin(dot(at, vec3(-121.0, 189.0, 143.0)) * PER_BLOCK + WindPhase.z),
		sin(dot(at, vec3(109.0, -151.0, 178.0)) * PER_BLOCK + WindPhase.y));
}

// How a quad moves
struct Sway {
	uint kind;
	// Of a plant: where its top goes, in blocks, and how high its ground lies, in steps of 1/2048
	vec2 lean;
	int ground;
	ivec3 origin;
	vec3 camera; // from the section, in blocks
};

// Nobody sees it farther away
float swayShare(vec3 from) {
	return 1.0 - smoothstep(64.0, 96.0, length(from));
}

// Asks two corners that lie across from each other, so that nobody has to guess on which side of an edge the quad is
Sway swayOf(uint quad, ivec3 origin, vec3 camera) {
	uvec4 a = CORNER(quad * 4u);
	uvec4 c = CORNER(quad * 4u + 2u);
	vec2 texel = vec2((a.w & 0xFFFFu) + (c.w & 0xFFFFu), (a.w >> 16) + (c.w >> 16)) / 131072.0;
	Sway sway = Sway(textureLod(Kinds, texel, 0.0).r, vec2(0.0), 0, origin, camera);
	if (sway.kind == PLANT || sway.kind == UPPER_HALF) {
		ivec3 block = ((place(a) + place(c)) / 2 - 16384) >> 11;
		vec3 middle = vec3(block) + 0.5;
		// Out of the wind there is little left of it
		float open = 0.15 + 0.85 * smoothstep(0.6, 0.95, float(a.y >> 24) / 240.0);
		sway.lean = bent(vec2((origin.xz + block.xz) & 1023)) * WindReach.x * open * swayShare(middle - camera);
		sway.ground = (block.y - (sway.kind == UPPER_HALF ? 1 : 0)) * 2048 + 16384;
	}
	return sway;
}

// Where a corner goes, in blocks
vec3 swayed(Sway sway, ivec3 at) {
	if (sway.kind == PLANT || sway.kind == UPPER_HALF) {
		float height = clamp(float(at.y - sway.ground) / 2048.0, 0.0, 2.0);
		return vec3(sway.lean * (height - 0.25 * height * max(height - 1.0, 0.0)), 0.0).xzy;
	}
	if (sway.kind == LEAVES) {
		vec3 inSection = vec3(at - 16384) / 2048.0;
		return trembling(vec3(sway.origin & 1023) + inSection) * WindReach.y * swayShare(inSection - sway.camera);
	}
	return vec3(0.0);
}
