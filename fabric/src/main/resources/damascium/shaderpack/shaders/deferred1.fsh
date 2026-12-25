#version 330 compatibility
// Gives light to everything that is not see-through, and puts the sky behind it
#include "/lib/common.glsl"

uniform vec3 cameraPosition;
uniform float frameTimeCounter;
uniform mat4 gbufferProjection;
uniform float viewHeight;


uniform sampler2D colortex0;
uniform sampler2D colortex1;
uniform sampler2D colortex4;
uniform vec3 shadowLightPosition;
uniform vec3 sunPosition;
uniform float rainStrength;
uniform float blindness;
uniform float darknessFactor;
uniform int frameCounter;
uniform int isEyeInWater;
uniform int heldBlockLightValue;
uniform int heldBlockLightValue2;
uniform bool hasSkylight;
uniform bool hasCeiling;

#include "/lib/space.glsl"
#include "/lib/sky.glsl"
#include "/lib/shadow.glsl"
#include "/lib/clouds.glsl"
#include "/lib/light.glsl"
#include "/lib/water.glsl"
#include "/lib/haze.glsl"
#include "/lib/blocks.glsl"
#include "/lib/heaven.glsl"

in vec2 uv;

/* RENDERTARGETS: 2,6 */
layout(location = 0) out vec3 picture;
layout(location = 1) out vec3 behindWater;

void main() {
	vec4 data = texelFetch(colortex1, ivec2(gl_FragCoord.xy), 0);
	vec2 what = unpack2(data.z);
	int material = int(what.x * 255.0 + 0.5);
	vec3 view;
	int seen = seenAt(uv, depthtex0, material == HAND ? 8.0 : 1.0, view);
	vec3 scene = toScene(view);
	float away = length(scene);
	vec3 sun = normalize(mat3(gbufferModelViewInverse) * sunPosition);
	vec3 light = normalize(mat3(gbufferModelViewInverse) * shadowLightPosition);
	if (seen == NOTHING) {
		picture = heaven(scene / away, sun, frameTimeCounter);
	} else {
		vec4 color = texelFetch(colortex0, ivec2(gl_FragCoord.xy), 0);
		vec3 paint = toLight(color.rgb);
		// The green of the game is that of a screen. Sun makes that of plants warmer
		float green = saturate(2.0 - 2.0 * max(paint.r, paint.b) / max(paint.g, 1e-4));
		paint = mix(paint, mix(vec3(luminance(paint)), paint, 0.92) * vec3(1.52, 1.16, 0.95), green);
		if (material == UNLIT) {
			picture = paint * 1.4;
		} else {
			vec3 normal = unpackNormal(data.y);
			vec2 levels = unpack2(data.x);
			if (isEyeInWater == 1) {
				// Water dims the light of the sky far more than a real sea would
				levels.y = sqrt(levels.y);
			}
			float held = float(max(heldBlockLightValue, heldBlockLightValue2)) / 15.0;
#if HELD_LIGHT > 0
			levels.x = max(levels.x, (held - away / 15.0) * HELD_LIGHT / 100.0);
#endif
#if TORCH_FLICKER > 0
			levels.x *= flicker(frameTimeCounter);
#endif
			vec3 straight = sunLight();
			vec3 world = scene + cameraPosition;
			float facing = facingSun(normal, light, material);
			float reached = 0.0;
			if (facing > 0.0 && (levels.y > 0.02 || !hasSkylight)) {
				reached = facing * cloudShadow(world, light, frameTimeCounter, rainStrength);
				if (seen == NEAR) {
					reached *= sunAt(scene, normal, facing, ditherAt(gl_FragCoord.xy, frameCounter));
				}
				// Beyond the shadow map only the light of the sky knows what is below a roof
				float open = hasSkylight ? smoothstep(0.55, 0.95, levels.y) : 1.0;
				if (isEyeInWater == 1) {
					reached *= caustics(world.xz + light.xz / light.y * world.y, frameTimeCounter, 4.0);
				}
				reached *= mix(1.0, open, seen == NEAR ? smoothstep(0.7 * shadowDistance, shadowDistance, away) : 1.0);
			}
			vec3 arrives = straight * reached + lightAround(normal, levels, color.a, skyLight(), straight);
			picture = paint * arrives;
			float bright = luminance(paint);
			if (material == GLOWING || material == LAVA || material == FIRE) {
				picture += paint * (material == GLOWING ? 1.5 : 2.6) * (0.35 + bright);
			} else if (material == GLOWING_SPOTS) {
				float hot = max(color.r, max(color.g, color.b));
				picture += paint * smoothstep(0.62, 0.95, hot) * 3.4;
			}
		}
		if (isEyeInWater == 0) {
			picture = hazy(picture, scene, sun, rainStrength);
		}
	}
#if CLOUDS > 0
	vec3 direction = scene / away;
	float toClouds = (CLOUD_LOW + (cameraPosition.y > CLOUD_LOW ? CLOUD_THICK : 0.0) - cameraPosition.y) / direction.y;
	if (hasSkylight && toClouds > 0.0 && (seen == NOTHING || toClouds < away)) {
#if CLOUD_STYLE == 0
		vec4 cloud = blockClouds(direction, seen == NOTHING ? 1e5 : away, light, sun, 1.0 / (gbufferProjection[1].y * viewHeight * 0.5));
#else
		vec4 cloud = textureLod(colortex4, uv, 0.0);
#endif
		picture = picture * cloud.a + cloud.rgb;
	}
#endif
	float bow = hasSkylight && isEyeInWater == 0 ? rainbowNow(sun) : 0.0;
	if (bow > 0.0) {
		picture += rainbow(scene / away, sun) * sunLight() * bow * 0.05 * (seen == NOTHING ? 1.0 : 1.0 - exp(-away / 220.0));
	}
	behindWater = picture;
}
