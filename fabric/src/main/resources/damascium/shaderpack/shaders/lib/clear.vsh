// Corners of what is see-through. It is drawn over the finished picture, so it needs all light at once
// TERRAIN  water, glass, ice
// DISTANT  far water
#include "/lib/common.glsl"
#include "/lib/jitter.glsl"
#include "/lib/materials.glsl"

uniform mat4 gbufferModelViewInverse;
#if defined TERRAIN && defined WAVING_WATER
uniform vec3 cameraPosition;
uniform float frameTimeCounter;
uniform float far;
#include "/lib/water.glsl"
#include "/lib/waving.glsl"
#endif
#ifdef DISTANT
uniform mat4 dhProjection;
#elif defined TERRAIN
in vec2 mc_Entity;
#endif

out vec4 tint;
out vec4 place;
out vec3 scene;
flat out vec3 normal;
flat out int material;
#ifdef TERRAIN
flat out int isFalling;
#endif

void main() {
	vec4 view = gl_ModelViewMatrix * gl_Vertex;
	place.xy = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
	place.zw = saturate((gl_TextureMatrix[1] * gl_MultiTexCoord1).xy * (16.0 / 15.0) - 0.5 / 15.0);
	tint = gl_Color;
	normal = normalize(mat3(gbufferModelViewInverse) * (gl_NormalMatrix * gl_Normal));
	scene = (gbufferModelViewInverse * view).xyz;
#ifdef DISTANT
	material = dhMaterialId == DH_BLOCK_WATER ? WATER : 0;
	gl_Position = dhProjection * view;
#else
#ifdef TERRAIN
	material = int(mc_Entity.x + 0.5) % 100;
	isFalling = int(int(mc_Entity.x + 0.5) == FALLING_WATER);
#ifdef WAVING_WATER
	if (material == WATER) {
		vec3 world = scene + cameraPosition;
		// Far terrain lies still, and there must be no step between both
		float lift = isSurface(world) ? risenAt(world.xz, frameTimeCounter) * (1.0 - smoothstep(0.6, 0.9, length(scene.xz) / far)) : 0.0;
		view.xyz += (gl_ModelViewMatrix * vec4(0.0, lift, 0.0, 0.0)).xyz;
		scene.y += lift;
	}
#endif
#else
	material = MATERIAL;
#endif
	gl_Position = gl_ProjectionMatrix * view;
#endif
	gl_Position.xy += jitter() * gl_Position.w;
}
