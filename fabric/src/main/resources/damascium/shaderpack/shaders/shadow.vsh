#version 330 compatibility
#extension GL_ARB_shader_image_load_store : enable
#include "/lib/common.glsl"
#include "/lib/materials.glsl"
#include "/lib/bend.glsl"

uniform mat4 shadowModelViewInverse;
uniform mat4 shadowModelView;
uniform vec3 cameraPosition;
uniform float frameTimeCounter;
uniform float rainStrength;
#include "/lib/waving.glsl"

in vec2 mc_Entity;
in vec2 mc_midTexCoord;

out vec2 place;
#include "/lib/filling.glsl"

void main() {
	place = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
	vec4 view = gl_ModelViewMatrix * gl_Vertex;
	int material = int(mc_Entity.x + 0.5) % 100;
#ifdef FILLS_VOXELS
	fillVoxel((shadowModelViewInverse * view).xyz);
#endif
	if (material >= PLANT && material <= HANGING) {
		vec3 world = (shadowModelViewInverse * view).xyz + cameraPosition;
		float open = saturate((gl_TextureMatrix[1] * gl_MultiTexCoord1).y * (16.0 / 15.0) - 0.5 / 15.0);
		view = shadowModelView * vec4(waved(world, material, gl_MultiTexCoord0.y < mc_midTexCoord.y, open, frameTimeCounter, rainStrength) - cameraPosition, 1.0);
	}
	gl_Position = gl_ProjectionMatrix * view;
	gl_Position.xy /= bendAt(gl_Position.xy);
	gl_Position.z *= FLATTER;
#ifdef FILLS_VOXELS
	// Glass and water are only drawn to get into the volume
	if (renderStage == MC_RENDER_STAGE_TERRAIN_TRANSLUCENT) {
		gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
	}
#endif
}
