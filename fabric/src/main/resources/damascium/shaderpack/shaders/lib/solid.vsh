// Corners of everything that is not see-through. deferred1.fsh gives it light
// TERRAIN  blocks of the world, they have a material and may wave
// MATERIAL  what it is otherwise
#include "/lib/common.glsl"
#include "/lib/jitter.glsl"
#include "/lib/materials.glsl"

uniform mat4 gbufferModelViewInverse;
#ifdef TERRAIN
uniform mat4 gbufferModelView;
uniform vec3 cameraPosition;
uniform float frameTimeCounter;
uniform float rainStrength;
#include "/lib/waving.glsl"
in vec2 mc_Entity;
in vec2 mc_midTexCoord;
#endif

out vec4 tint;
out vec4 place; // in the texture, and the light
flat out vec2 surface; // normal, and material with smoothness

void main() {
	vec4 view = gl_ModelViewMatrix * gl_Vertex;
	place.xy = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
	place.zw = saturate((gl_TextureMatrix[1] * gl_MultiTexCoord1).xy * (16.0 / 15.0) - 0.5 / 15.0);
	tint = gl_Color;
	vec3 normal = normalize(mat3(gbufferModelViewInverse) * (gl_NormalMatrix * gl_Normal));
#ifdef TERRAIN
	int material = int(mc_Entity.x + 0.5);
	if (material >= PLANT && material <= HANGING) {
		vec3 world = (gbufferModelViewInverse * view).xyz + cameraPosition;
		vec3 moved = waved(world, material, gl_MultiTexCoord0.y < mc_midTexCoord.y, place.w, frameTimeCounter, rainStrength) - cameraPosition;
		view = gbufferModelView * vec4(moved, 1.0);
		normal = material <= PLANT_TOP ? vec3(0.0, 1.0, 0.0) : normal;
	}
#else
	int material = MATERIAL;
#endif
	surface = vec2(packNormal(normal), pack2(vec2(float(max(material, 0)) / 255.0, 0.0)));
	gl_Position = gl_ProjectionMatrix * view;
	gl_Position.xy += jitter() * gl_Position.w;
}
