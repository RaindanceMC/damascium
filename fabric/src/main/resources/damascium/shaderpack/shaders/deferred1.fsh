#version 330 compatibility
// Gives light to everything that is not see-through, and puts the sky behind it
#include "/lib/common.glsl"

uniform vec3 cameraPosition;
uniform float frameTimeCounter;
uniform mat4 gbufferProjection;
uniform float viewHeight;

#include "/lib/space.glsl"
#include "/lib/sky.glsl"
#include "/lib/shadow.glsl"
#include "/lib/clouds.glsl"
#include "/lib/light.glsl"
#include "/lib/water.glsl"
#include "/lib/haze.glsl"
#include "/lib/blocks.glsl"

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

in vec2 uv;

/* RENDERTARGETS: 2,6 */
layout(location = 0) out vec3 picture;
layout(location = 1) out vec3 behindWater;

float random(vec2 cell) {
	return fract(sin(dot(cell, vec2(127.1, 311.7))) * 43758.5453);
}

vec3 stars(vec3 direction, vec3 sun) {
	// They turn with the sun
	vec3 east = normalize(cross(vec3(0.0, 0.0, 1.0), sun));
	vec3 at = vec3(dot(direction, sun), dot(direction, east), dot(direction, cross(sun, east)));
	vec3 size = abs(at);
	vec2 side = size.x > size.y && size.x > size.z ? at.yz / size.x : size.y > size.z ? at.xz / size.y + 7.0 : at.xy / size.z + 17.0;
	vec2 cell = floor(side * 90.0);
	float number = random(cell);
	if (number < 0.965) {
		return vec3(0.0);
	}
	vec2 off = fract(side * 90.0) - 0.5 - 0.5 * (vec2(random(cell + 3.1), random(cell + 5.7)) - 0.5);
	float bright = square(square(random(cell + 9.3))) * 1.6 + 0.12;
	return mix(vec3(1.0, 0.82, 0.66), vec3(0.72, 0.84, 1.0), random(cell + 1.7)) * bright * smoothstep(0.16, 0.02, length(off));
}

vec3 skyBehind(vec3 direction, vec3 sun) {
	vec3 light = skyAt(direction, sun);
	if (!hasSkylight) {
		return hasCeiling ? light : light + stars(direction, normalize(vec3(0.3, 0.8, 0.5))) * 0.5 + vec3(0.05, 0.02, 0.08) * square(1.0 - abs(direction.y));
	}
	float clear = 1.0 - rainStrength;
	float isUp = smoothstep(-0.02, 0.05, direction.y);
	float night = smoothstep(0.02, -0.16, sun.y);
	if (night > 0.0) {
		light += stars(direction, sun) * night * clear * isUp * 0.55;
	}
	float toSun = dot(direction, sun);
	vec3 disc = sunLight() + 0.4;
	light += disc * smoothstep(0.99935, 0.99965, toSun) * clear * isUp * 9.0;
	light += disc * pow(saturate(toSun), 700.0) * 0.55 * clear * isUp;
	float toMoon = -toSun;
	if (toMoon > 0.999 && night > 0.0) {
		vec2 spot = vec2(dot(direction, normalize(cross(sun, vec3(0.0, 0.0, 1.0)))), direction.z);
		float grey = 0.75 + 0.35 * textureLod(clouds, spot * 9.0, 0.0).r;
		light += vec3(0.80, 0.88, 1.0) * grey * smoothstep(0.99945, 0.99965, toMoon) * clear * isUp * 0.9 * night;
	}
	return light;
}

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
		picture = skyBehind(scene / away, sun);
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
			levels.x = max(levels.x, held - away / 15.0);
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
	behindWater = picture;
}
