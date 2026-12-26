// Goes over the sections and tests them against the depth of what is drawn already. Runs twice per frame:
// OPAQUE   hands on the quads of sections that could be seen
// BLENDED  the translucent layers, keeping their far to near order
// SHADOW   everything that can throw a shadow into the picture, once per frame and without looking at any depth
layout(local_size_x = 64) in;

#include "frame.glsl"
#include "depth.glsl"

struct Section {
	int x, y, z;
	uint low, high; // bounds in 1/4 block, 8 bits per axis, shifted by 8 blocks
	uint base;
	uint counts[(LAYERS * 7 + BLENDS + 1) / 2]; // two per word: opaque layers with seven sides each, then those that blend
	uint leaks; // sides of the solid layer that have faces of something else than closed blocks
};

layout(std430, binding = 0) readonly buffer Sections { Section sections[]; };
layout(std430, binding = 1) readonly buffer Order { uint order[]; };
#if defined(BLENDED) || defined(SHADOW)
layout(std430, binding = 3) writeonly buffer Commands { Command commands[]; };
#else
layout(std430, binding = 5) writeonly buffer Work { uvec2 work[]; };
#endif

#ifndef VULKAN
uniform int Total;
uniform int Region; // commands reserved per blended layer, or entries
uniform ivec3 CameraBlock;
uniform vec3 CameraOffset;
#endif
#ifdef SHADOW
#ifdef COUNTED
layout(std430, binding = 2) buffer Lengths { Counter lengths[5]; }; // of the lists of commands
#endif
uniform vec4 Planes[15];
uniform int PlaneCount;
uniform float Reach;
uniform float Close; // up to here everything is on the map, 0 if only shadows matter
uniform float Spare;
uniform bool Water; // only the translucent layer, or only the others
uniform int Lit; // the sides the light falls on
const float MARGIN = 1.125; // as in ShadowLight
#else
#ifndef VULKAN
uniform vec4 Planes[6];
uniform vec3 Eye; // from the camera
#endif
const int PlaneCount = 6;
const float EDGE_ON = 0.001;
#endif
#include "planes.glsl"
#if defined(OPAQUE) && defined(LOOSE)
uniform vec3 Tilt; // how far a shader pack or the wind may turn faces, per layer. See docs/PROOF.md, lemma 41
uniform float TiltReach; // none is turned farther away
#endif

uint count(uint slot, int index) {
	return (sections[slot].counts[index >> 1] >> ((index & 1) * 16)) & 0xFFFFu;
}

#ifdef OPAQUE
// Splits a run of quads into the blocks of 32 the next step works on. Reserves space for all of them at once, because
// every section on the graphics card wants the same counter
void handOn(int layer, uint first, uint quads) {
	uint last = first + quads - 1u;
	uint from = first >> 5;
	uint to = last >> 5;
	uint count = to - from + 1u;
	uint entry = atomicAdd(entries, count);
	if (entry + count > uint(Region)) {
		return; // cannot happen, there is room for every run
	}
	uint groups = (entry + count + 1u) / 2u;
	atomicMax(groupsX, min(groups, ROW));
	if (groups > ROW) {
		atomicMax(groupsY, (groups + ROW - 1u) / ROW);
	}
	for (uint block = from; block <= to; block++) {
		uint mask = 0xFFFFFFFFu;
		if (block == from) {
			mask &= 0xFFFFFFFFu << (first & 31u);
		}
		if (block == to) {
			mask &= 0xFFFFFFFFu >> (31u - (last & 31u));
		}
		work[entry++] = uvec2(block | uint(layer) << 27, mask);
	}
}

void handOnSides(uint slot, vec3 low, vec3 high) {
#ifdef LOOSE
	// A section that begins within that reach may end up to 48 blocks behind it
	vec3 away = min(max(abs(low - Eye), abs(high - Eye)), TiltReach + 48.0);
#endif
	uint first = sections[slot].base;
	for (int layer = 0; layer < LAYERS; layer++) {
		vec3 edge = vec3(EDGE_ON);
#ifdef LOOSE
		edge += Tilt[layer] * (away.yzx + away.zxy);
#endif
		// Order of sides as in Quads: down, west, north, any, up, south, east
		bool faces[7] = bool[7](high.y > Eye.y - edge.y, high.x > Eye.x - edge.x, high.z > Eye.z - edge.z, true,
			low.y < Eye.y + edge.y, low.z < Eye.z + edge.z, low.x < Eye.x + edge.x);
		uint start = first;
		uint run = 0u;
		for (int side = 0; side < 7; side++) {
			uint quads = count(slot, layer * 7 + side);
			if (quads != 0u) {
				if (faces[side]) {
					if (run == 0u) {
						start = first;
					}
					run += quads;
				} else if (run != 0u) {
					handOn(layer, start, run);
					run = 0u;
				}
				first += quads;
			}
		}
		if (run != 0u) {
			handOn(layer, start, run);
		}
	}
}
#endif

#ifdef SHADOW
void draw(int list, uint first, uint quads, bool could, uint slot) {
#ifdef COUNTED
	if (could && quads != 0u) {
		commands[list * Region + int(atomicAdd(lengths[list].count, 1u))] = Command(quads * 6u, 1u, 0u, int(first * 4u), slot);
	}
#else
	commands[list * Region + int(gl_GlobalInvocationID.x)] = Command(quads * 6u, could && quads != 0u ? 1u : 0u, 0u, int(first * 4u), slot);
#endif
}

// Draws those sides of an opaque layer that are wanted, one bit each. They make at most two runs, a third one joins the second
void drawSides(uint slot, int layer, uint first, uint wanted, bool could) {
	uint starts[2] = uint[2](first, first);
	uint quads[2] = uint[2](0u, 0u);
	int run = 0;
	uint gap = 0u;
	for (int side = 0; side < 7; side++) {
		uint more = count(slot, layer * 7 + side);
		first += more;
		if (((wanted >> side) & 1u) == 0u) {
			gap += more;
			continue;
		}
		if (gap != 0u && quads[0] != 0u) {
			if (run == 0) {
				run = 1;
			} else {
				quads[1] += gap;
			}
		}
		gap = 0u;
		if (quads[run] == 0u) {
			starts[run] = first - more;
		}
		quads[run] += more;
	}
	draw(layer == 0 ? 0 : layer + 1, starts[0], quads[0], could, slot);
	if (layer == 0) {
		draw(1, starts[1], quads[1], could, slot);
	}
}

// Whether the section begins less than so many blocks away from the camera along each axis
bool isWithin(float reach, vec3 origin) {
	return all(lessThan(origin - MARGIN, vec3(reach))) && all(greaterThan(origin + 16.0 + MARGIN, vec3(-reach)));
}

// Only the solid layer leaves out sides, and not even that one if the section casts its shadow as a whole, see ShadowCasters
void castShadow(uint slot, bool whole, vec3 origin, vec3 low, vec3 high) {
	bool could = isWithin(Reach, origin) && (Close > 0.0 && isWithin(Close, origin) || inView(low - Spare, high + Spare));
	uint first = sections[slot].base;
	for (int layer = 0; layer < LAYERS; layer++) {
		if (!Water) {
			drawSides(slot, layer, first, layer == 0 && !whole ? uint(Lit) | sections[slot].leaks : 127u, could);
		}
		for (int side = 0; side < 7; side++) {
			first += count(slot, layer * 7 + side);
		}
	}
	if (Water) {
		draw(LAYERS + 1, first, count(slot, LAYERS * 7), could, slot);
	}
}
#endif

#ifdef BLENDED
void drawTranslucent(int index, uint slot, bool could) {
	uint first = sections[slot].base;
	for (int i = 0; i < LAYERS * 7; i++) {
		first += count(slot, i);
	}
	for (int i = 0; i < BLENDS; i++) {
		uint quads = count(slot, LAYERS * 7 + i);
		commands[i * Region + index] = Command(quads * 6u, could && quads != 0u ? 1u : 0u, 0u, int(first * 4u), slot);
		first += quads;
	}
}
#endif

vec3 unpackBound(vec3 origin, uint bound) {
	return origin + vec3(bound & 0xFFu, (bound >> 8) & 0xFFu, (bound >> 16) & 0xFFu) / 4.0 - 8.0;
}

void main() {
	int index = int(gl_GlobalInvocationID.x);
	if (index >= Total) {
		return;
	}
	uint slot = order[index];
#ifdef SHADOW
	bool whole = slot >> 31 != 0u;
	slot &= 0x7FFFFFFFu;
#endif
	vec3 origin = vec3(ivec3(sections[slot].x, sections[slot].y, sections[slot].z) - CameraBlock) - CameraOffset;
	vec3 low = unpackBound(origin, sections[slot].low);
	vec3 high = unpackBound(origin, sections[slot].high);
#ifdef SHADOW
	castShadow(slot, whole, origin, low, high);
#else
#ifdef LOOSE
#ifdef OPAQUE
	float loose = max(Loose.x, max(Loose.y, Loose.z));
#else
	float loose = Loose.w;
#endif
	// The planes are those of a picture that nobody shifts
	float beside = spare(low, high - low, loose, false);
	bool could = inView(low - beside, high + beside);
	float more = spare(low, high - low, loose);
	low -= more;
	high += more;
	could = could && look(low, high - low) == VISIBLE;
#else
	bool could = inView(low, high) && look(low, high - low) == VISIBLE;
#endif
#ifdef OPAQUE
	if (could) {
		handOnSides(slot, low, high);
	}
#endif
#ifdef BLENDED
	drawTranslucent(index, slot, could);
#endif
#endif
}
