#version 430 compatibility
// How bright each side of each block around the player is. A ray that ends there only has to look it up, and as the light of all other sides is
// in it already, light may be thrown back as often as it likes. An eighth of the volume gets a new ray per side in each picture
#include "/lib/common.glsl"
#include "/lib/sky.glsl"
#include "/lib/shadow.glsl"
#include "/lib/clouds.glsl"
#include "/lib/light.glsl"
#include "/lib/glow.glsl"
#include "/lib/rays.glsl"
#include "/lib/waking.glsl"

layout(local_size_x = 8, local_size_y = 8, local_size_z = 8) in;
#if LIGHT_REACH == 32
const ivec3 workGroups = ivec3(64, 1, 1);
#elif LIGHT_REACH == 48
const ivec3 workGroups = ivec3(216, 1, 1);
#elif LIGHT_REACH == 64
const ivec3 workGroups = ivec3(512, 1, 1);
#elif LIGHT_REACH == 96
const ivec3 workGroups = ivec3(1728, 1, 1);
#elif LIGHT_REACH == 128
const ivec3 workGroups = ivec3(4096, 1, 1);
#else
const ivec3 workGroups = ivec3(9216, 1, 1);
#endif

layout(r11f_g11f_b10f) uniform writeonly image3D faces;
uniform mat4 gbufferModelViewInverse;
uniform vec3 shadowLightPosition;
uniform vec3 sunPosition;
uniform vec3 cameraPosition;
uniform float frameTimeCounter;
uniform float rainStrength;
uniform int frameCounter;
uniform bool hasSkylight;
uniform ivec2 eyeBrightnessSmooth;
#include "/lib/arriving.glsl"

uint partsAt(ivec3 place) {
	bool isInside = all(greaterThanEqual(place, ivec3(0))) && all(lessThan(place, VOLUME));
	return isInside ? texelFetch(painted, slotOf(place), 0).r >> 24 : 0xFFu;
}

void main() {
	int index = int(gl_WorkGroupID.x) * 8 + frameCounter % 8;
	uint rays = bricks[index].rays;
	barrier();
	if (gl_LocalInvocationIndex == 0u) {
		bricks[index].rays = min(rays + 1u, 1000u);
	}
	ivec3 slot = ivec3(index % BRICKS.x, index / BRICKS.x % BRICKS.y, index / BRICKS.x / BRICKS.y) * 8 + ivec3(gl_LocalInvocationID);
	uint paint = texelFetch(painted, slot, 0).r;
	if (paint >> 24 == 0u) {
		return;
	}
	ivec3 start = volumeStart();
	ivec3 place = ivec3(uvec3(slot - inVolume(start) + VOLUME) % uvec3(VOLUME));
	vec3 color = paintOf(paint);
	vec3 sun = normalize(mat3(gbufferModelViewInverse) * sunPosition);
	vec3 light = normalize(mat3(gbufferModelViewInverse) * shadowLightPosition);
	int number = frameCounter / 8;
	float share = max(1.0 / float(rays + 1u), 0.07);
	for (int side = 0; side < 6; side++) {
		vec3 normal = SIDES[side];
		if (partsAt(place + ivec3(normal)) == 0xFFu) {
			continue;
		}
		vec2 pixel = vec2(slot.xz) + vec2(slot.y * 13 + side * 7, slot.y * 29 + side * 3);
		vec3 aside = vec3(spreadAt(pixel + 31.0, number), 0.5) - 0.5;
		aside = side < 2 ? aside.xzy : side < 4 ? aside : aside.zxy;
		vec3 from = vec3(place) + 0.5 + normal * 0.502 + aside * 0.9;
		vec3 arrives = glowLight(texelFetch(glowing, slotOf(place + ivec3(normal)), 0).rgb);
		vec3 scene = fromVolume(from);
		float facing = dot(normal, light);
		if (facing > 0.0) {
			arrives += sunLight() * facing * sunAt(scene, normal, facing, 0.0) * cloudShadow(scene + cameraPosition, light, frameTimeCounter, rainStrength);
		}
		arrives += arrivesAlong(from, aroundNormal(normal, spreadAt(pixel, number)), sun);
		ivec3 at = faceAt(slot, side);
		vec3 before = texelFetch(facesLit, at, 0).rgb;
		vec3 now = min(color * arrives, vec3(60.0));
		// Never black, that stands for a side nobody has looked at yet
		imageStore(faces, at, vec4(max(before == vec3(0.0) ? now : mix(before, now, share), vec3(1e-4)), 1.0));
	}
}
