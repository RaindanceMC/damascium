// Writes the blocks into the volume of lib/voxels.glsl while they are drawn into the shadow map. Our mod does that itself
#if defined VOXELS && !defined IS_DAMASCIUM
#define FILLS_VOXELS
#include "/lib/torch.glsl"
#include "/lib/voxels.glsl"

const float voxelDistance = float(LIGHT_REACH);

layout(r16ui) uniform writeonly uimage3D voxels;
#ifdef RAYS
layout(r32ui) uniform uimage3D paints;
#endif
uniform sampler2D gtexture;
uniform int renderStage;

in vec4 at_midBlock;

const int ONLY_PART = 40;

void fillVoxel(vec3 scene) {
	bool isTerrain = renderStage >= MC_RENDER_STAGE_TERRAIN_SOLID && renderStage <= MC_RENDER_STAGE_TERRAIN_CUTOUT || renderStage == MC_RENDER_STAGE_TERRAIN_TRANSLUCENT;
	if (gl_VertexID % 4 != 0 || !isTerrain) {
		return;
	}
	ivec3 block = ivec3(floor(scene + at_midBlock.xyz / 64.0 + cameraPositionFract)) + cameraPositionInt;
	ivec3 inside = block - volumeStart();
	if (any(lessThan(inside, ivec3(0))) || any(greaterThanEqual(inside, VOLUME))) {
		return;
	}
	int name = int(mc_Entity.x + 0.5);
	uint light = uint(at_midBlock.w + 0.5);
	uint kind;
	if (name >= int(NAMED_VOXEL) && (light > 0u || name % 100 == GLASS)) {
		kind = uint(name) | light / 2u << 12;
	} else if (light > 0u) {
		vec3 color = toLight(textureLod(gtexture, mc_midTexCoord, 3.0).rgb);
		color *= float(light) / 15.0 / max(max(color.r, max(color.g, color.b)), 0.01);
		uvec3 bits = uvec3(color * 31.0 + 0.5);
		kind = LIGHT_VOXEL | bits.r << 10 | bits.g << 5 | bits.b;
	} else if (name == LEAVES) {
		kind = LEAVES_VOXEL;
	} else if (name == WATER) {
		kind = WATER_VOXEL;
	} else if (name % 100 == GLASS) {
		kind = CLEAR_VOXEL;
	} else if (name == ONLY_PART || name == METAL_PART || name == POLISHED_PART) {
		kind = PART_VOXEL;
	} else if (renderStage != MC_RENDER_STAGE_TERRAIN_CUTOUT && renderStage != MC_RENDER_STAGE_TERRAIN_TRANSLUCENT) {
		// Grass is among those with smaller textures far away
		kind = WALL_VOXEL;
	} else {
		return;
	}
	imageStore(voxels, inVolume(block), uvec4(kind));
#ifdef RAYS
	bool isWhole = kind == WALL_VOXEL || kind == CLEAR_VOXEL || kind == LEAVES_VOXEL || kind >= NAMED_VOXEL && renderStage != MC_RENDER_STAGE_TERRAIN_CUTOUT;
	uvec3 color = uvec3(saturate(textureLod(gtexture, mc_midTexCoord, 4.0).rgb * gl_Color.rgb) * 255.0);
	uint paint = color.r | color.g << 8 | color.b << 16 | (isWhole ? 0xFF000000u : 0u);
	// The upper side counts, the others only as long as nobody has drawn it
	if (gl_Normal.y > 0.5) {
		imageStore(paints, inVolume(block), uvec4(paint));
	} else {
		imageAtomicCompSwap(paints, inVolume(block), 0u, paint);
	}
#endif
}
#endif
