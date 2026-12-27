#version 330 compatibility
#include "/lib/common.glsl"
#include "/lib/jitter.glsl"
#include "/lib/materials.glsl"

uniform mat4 gbufferModelViewInverse;
uniform mat4 dhProjection;

const int PLANTS = 16; // damascium.farPlants

out vec4 tint;
out vec2 levels;
flat out vec2 surface;

void main() {
	vec4 view = gl_ModelViewMatrix * gl_Vertex;
	levels = saturate((gl_TextureMatrix[1] * gl_MultiTexCoord1).xy * (16.0 / 15.0) - 0.5 / 15.0);
	tint = gl_Color;
	int material = dhMaterialId == PLANTS ? PLANT : dhMaterialId == DH_BLOCK_LEAVES ? LEAVES : dhMaterialId == DH_BLOCK_LAVA ? LAVA : dhMaterialId == DH_BLOCK_ILLUMINATED ? GLOWING
		: dhMaterialId == DH_BLOCK_SNOW ? SNOW : 0;
	if (material == PLANT) {
		tint.rgb *= bladeShade(gl_MultiTexCoord0.y < 0.5);
	}
	vec3 normal = normalize(mat3(gbufferModelViewInverse) * (gl_NormalMatrix * gl_Normal));
	surface = vec2(packNormal(normal), pack2(vec2(float(material) / 255.0, 0.0)));
	gl_Position = dhProjection * view;
	gl_Position.xy += jitter() * gl_Position.w;
}
