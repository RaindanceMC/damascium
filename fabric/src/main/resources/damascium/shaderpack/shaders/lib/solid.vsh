// Corners of everything that is not see-through. deferred1.fsh gives it light
// TERRAIN  blocks of the world, they have a material and may wave
// MATERIAL  what it is otherwise
// TEXT  names above heads, and what else people write into the air
// MAPPED  resource packs may say more about it, see lib/maps.glsl
// ROUNDED  the light goes by the normals of all corners. Capes are cloth, see damascium.smoothNormals
#include "/lib/common.glsl"
#if RESOURCE_MAPS == 0
#undef MAPPED
#endif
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

#ifdef TEXT
uniform sampler2D gameLight;
#endif

out vec4 tint;
out vec4 place; // in the texture, and the light
flat out vec2 surface; // normal, and material with smoothness
#ifdef ROUNDED
out vec3 rounded;
#endif
#ifdef MAPPED
in vec4 at_tangent;
flat out vec4 along; // where u grows in the world, and whether v goes the other way round
#if defined TERRAIN && PARALLAX > 0
flat out vec4 sprite; // the middle of the texture, and half of its size
out vec3 fromEye;
#endif
#endif

void main() {
	vec4 view = gl_ModelViewMatrix * gl_Vertex;
	place.xy = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
	place.zw = saturate((gl_TextureMatrix[1] * gl_MultiTexCoord1).xy * (16.0 / 15.0) - 0.5 / 15.0);
	tint = gl_Color;
	vec3 normal = normalize(mat3(gbufferModelViewInverse) * (gl_NormalMatrix * gl_Normal));
#ifdef TERRAIN
	int material = materialOf(mc_Entity.x);
	if (material >= PLANT && material <= HANGING) {
		vec3 world = (gbufferModelViewInverse * view).xyz + cameraPosition;
		bool isTop = gl_MultiTexCoord0.y < mc_midTexCoord.y;
		vec3 moved = waved(world, material, isTop, place.w, frameTimeCounter, rainStrength) - cameraPosition;
		view = gbufferModelView * vec4(moved, 1.0);
		normal = material <= PLANT_TOP ? vec3(0.0, 1.0, 0.0) : normal;
		if (material == PLANT) {
			// Little light finds its way down between the blades
			tint.rgb *= 1.0 + (isTop ? 0.15 : -0.42) * BLADE_SHADE / 100.0;
		}
	}
#ifdef WAVING_LAVA
	if (material == LAVA) {
		vec3 world = (gbufferModelViewInverse * view).xyz + cameraPosition;
		view += gl_ModelViewMatrix * vec4(0.0, lifted(world, frameTimeCounter * 0.4), 0.0, 0.0);
	}
#endif
#else
	int material = MATERIAL;
#ifdef TEXT
	// It has to be as easy to read as without a pack, in the rain and with the sun behind it
	normal = vec3(0.0, 1.0, 0.0);
	if (tint.a > 0.9) {
		material = WRITTEN;
		tint.rgb *= textureLod(gameLight, (gl_TextureMatrix[1] * gl_MultiTexCoord1).xy, 0.0).rgb;
	}
#endif
#endif
#ifdef MAPPED
	// It has no direction if the whole face shows a single point of its texture
	vec3 aside = mat3(gbufferModelViewInverse) * (gl_NormalMatrix * at_tangent.xyz);
	along = vec4(aside / max(length(aside), 1e-6), at_tangent.w);
#if defined TERRAIN && PARALLAX > 0
	sprite = vec4(mc_midTexCoord, abs(gl_MultiTexCoord0.xy - mc_midTexCoord));
	fromEye = mat3(gbufferModelViewInverse) * view.xyz;
#endif
#endif
#ifdef ROUNDED
	rounded = normal;
#endif
	surface = vec2(packNormal(normal), pack2(vec2(float(max(material, 0)) / 255.0, 0.0)));
	gl_Position = gl_ProjectionMatrix * view;
	gl_Position.xy += jitter() * gl_Position.w;
}
