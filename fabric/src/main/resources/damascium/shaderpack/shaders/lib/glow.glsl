// What the light of blocks looks like at some place, for everything that is lit by it. How bright it is the game knows better, there nothing
// flickers and nothing leaks. So only the color comes out of the volume, see lib/voxels.glsl
#include "/lib/voxels.glsl"

uniform sampler3D glowing;

vec3 glowAt(vec3 at) {
	vec3 place = mod(at + vec3(inVolume(cameraPositionInt)), vec3(VOLUME));
	if (all(greaterThan(place, vec3(0.5))) && all(lessThan(place, vec3(VOLUME) - 0.5))) {
		return textureLod(glowing, place / vec3(VOLUME), 0.0).rgb;
	}
	// Where the volume begins anew the graphics card cannot mix both sides
	vec3 corner = floor(place - 0.5);
	vec3 part = place - 0.5 - corner;
	vec3 sum = vec3(0.0);
	for (int i = 0; i < 8; i++) {
		ivec3 next = ivec3(i & 1, i >> 1 & 1, i >> 2);
		vec3 share = mix(1.0 - part, part, vec3(next));
		sum += texelFetch(glowing, inVolume(ivec3(corner) + next), 0).rgb * (share.x * share.y * share.z);
	}
	return sum;
}

// Turns a color into light that is as bright as that of a torch
vec3 asTorch(vec3 hue) {
	const float BRIGHT = max(TORCH.r, max(TORCH.g, TORCH.b));
	hue = max(mix(vec3(luminance(hue)), hue, LIGHT_SATURATION / 100.0), 0.0);
	hue /= max(hue.r, max(hue.g, hue.b));
	return hue * BRIGHT * LIGHT_STRENGTH / 100.0;
}

// 1 in the volume, less towards its edge, and 0 outside
float insideVolume(vec3 scene) {
	vec3 rest = vec3(VOLUME) * 0.5 - 8.0 - abs(scene + cameraPositionFract);
	return saturate(min(rest.x, min(rest.y, rest.z)) / 8.0);
}

// Of a place as seen from the camera, and the side that it is on
vec3 torchColorAt(vec3 scene, vec3 normal) {
	float inside = insideVolume(scene);
	if (inside <= 0.0) {
		return TORCH;
	}
	vec3 glow = glowAt(scene + cameraPositionFract + normal * 0.5);
	float most = max(glow.r, max(glow.g, glow.b));
	return most < 1e-3 ? TORCH : mix(TORCH, asTorch(glow / most), inside);
}

// Item is a number of item.properties
vec3 colorOfHand(int item) {
	return item > 0 ? asTorch(hueOf(uint(item))) : TORCH;
}
