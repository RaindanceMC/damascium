#version 330 compatibility
// Gives light to everything that is not see-through, and puts the sky behind it
#include "/lib/common.glsl"
#include "/lib/targets.glsl"

uniform vec3 cameraPosition;
uniform float frameTimeCounter;
uniform float viewWidth;
uniform float viewHeight;
uniform sampler2D colortex0;
uniform sampler2D colortex1;
uniform sampler2D colortex4;
uniform vec3 shadowLightPosition;
uniform vec3 sunPosition;
uniform float rainStrength;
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
#include "/lib/gloss.glsl"
#if HIGH_CLOUDS > 0
#include "/lib/veil.glsl"
#endif
#include "/lib/seasons.glsl"
#if LIGHTNING > 0
#include "/lib/storm.glsl"
#endif
#if RELIEF > 0
#include "/lib/relief.glsl"
#endif
#ifdef VOXELS
#include "/lib/glow.glsl"
uniform int heldItemId;
uniform int heldItemId2;
#endif
#if RAY_LIGHT > 0
#include "/lib/raylight.glsl"
#endif
#if RAY_MIRRORS > 1 || SUN_RAYS > 1
#include "/lib/rays.glsl"
#endif
#if RAY_MIRRORS > 1
#include "/lib/arriving.glsl"
#include "/lib/worldmirror.glsl"
#include "/lib/polished.glsl"
#endif

in vec2 uv;

/* RENDERTARGETS: 2,6 */
layout(location = 0) out vec3 picture;
layout(location = 1) out vec3 behindWater;

#if AMBIENT_OCCLUSION > 0
// It was worked out for every second pixel. Of the four around this one, those count that are as far away
float openCorners(float away) {
	vec2 at = gl_FragCoord.xy * 0.5 - 0.5;
	ivec2 first = ivec2(floor(at));
	vec2 f = fract(at);
	float sum = 0.0;
	float weights = 1e-4;
	for (int i = 0; i < 4; i++) {
		ivec2 side = ivec2(i & 1, i >> 1);
		vec2 there = texelFetch(colortex8, first + side, 0).rg;
		float weight = (side.x == 1 ? f.x : 1.0 - f.x) * (side.y == 1 ? f.y : 1.0 - f.y) + 0.02;
		weight *= exp(-abs(there.r - away) / (0.03 * away + 0.05));
		sum += there.g * weight;
		weights += weight;
	}
	return (sum + 1e-4) / weights;
}
#endif

#if OUTLINES > 0
float outlineAt(float away, vec2 size) {
	float most = 0.0;
	const ivec2 SIDES[4] = ivec2[4](ivec2(1, 0), ivec2(-1, 0), ivec2(0, 1), ivec2(0, -1));
	float opposite = 0.0;
	for (int i = 0; i < 4; i++) {
		vec3 view;
		int seen = seenAt((gl_FragCoord.xy + vec2(SIDES[i])) / size, depthtex0, 1.0, view);
		float behind = seen == NOTHING ? 1e3 : -view.z - away;
		most = max(most, behind);
		opposite += clamp(behind, -away, away);
	}
	return saturate(min(most, opposite) / (0.02 * away + 0.15) - 1.0) * OUTLINE_STRENGTH / 100.0 * exp(-away / 90.0);
}
#endif

#if LIGHT_LEVELS > 0
// Paints the light of a block onto the ground above it
vec3 lightLevel(vec3 world, vec2 levels) {
	vec2 within = abs(fract(world.xz) - 0.5);
	int torch = int(levels.x * 15.0 + 0.5);
	int sky = int(levels.y * 15.0 + 0.5);
	bool isFree = max(within.x, within.y) > 0.40;
#if LIGHT_LEVELS == 1
	if (isFree || torch > 0) {
		return vec3(-1.0);
	}
	return sky > 7 ? vec3(0.75, 0.55, 0.03) : vec3(0.75, 0.05, 0.03);
#else
	// A bar for each of the fifteen levels, from dark red to green
	vec2 at = fract(world.xz);
	if (isFree || at.x > 0.1 + 0.8 * float(max(torch, 1)) / 15.0) {
		return vec3(-1.0);
	}
	return torch == 0 ? sky > 7 ? vec3(0.75, 0.55, 0.03) : vec3(0.75, 0.05, 0.03) : mix(vec3(0.60, 0.30, 0.04), vec3(0.06, 0.60, 0.12), float(torch) / 15.0);
#endif
}
#endif

// The back of a name tag is see-through and leaves no depth, so the light only finds sky there. What it did to the empty buffer happens to the sky
vec3 behindTags(vec3 sky, vec3 color) {
	vec3 empty = colortex0ClearColor.rgb;
	return sky * toLight(min(color / empty, 1.0)) + toLight(max(color, empty)) - toLight(empty);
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
		picture = heaven(scene / away, sun, frameTimeCounter);
#if HIGH_CLOUDS > 0
		if (hasSkylight) {
			vec4 high = veil(scene / away, light, sun, frameTimeCounter, rainStrength);
			picture = mix(picture, high.rgb, high.a);
		}
#endif
	} else {
		vec4 color = texelFetch(colortex0, ivec2(gl_FragCoord.xy), 0);
		vec3 paint = toLight(color.rgb);
		// The green of the game is that of a screen. That of leaves gets warmer, that of meadows softer, and blades stand out from the ground
		float green = saturate(2.0 - 2.0 * max(paint.r, paint.b) / max(paint.g, 1e-4));
		vec3 growing = material == LEAVES || material == HANGING ? vec3(1.55, 1.24, 0.62)
			: material == PLANT || material == PLANT_TOP ? vec3(1.50, 1.18, 1.12) : vec3(1.12, 0.96, 0.92);
		paint = mix(paint, mix(vec3(luminance(paint)), paint, 0.92) * growing, green);
		if (material == LEAVES || material == HANGING) {
			// Between the leaves it is darker
			paint *= mix(0.58, 1.38, smoothstep(0.12, 0.46, luminance(color.rgb)));
		}
		if (material == UNLIT) {
			picture = paint * 1.4;
		} else if (material == WRITTEN) {
			// Pure white would glow
			picture = undeveloped(paint * 0.9);
		} else {
			vec3 normal = unpackNormal(data.y);
			vec2 levels = unpack2(data.x);
			vec3 world = scene + cameraPosition;
			bool isPlant = material == PLANT || material == PLANT_TOP;
#if SEASON > 0
			paint = inSeason(paint, green, material, world, normal, levels.y);
#endif
			float open = seen == NEAR && normal.y > 0.9 && !isPlant && material != LEAVES && material != HANGING && material < HAND ? levels.y : 0.0;
#if WET_GROUND > 0
			paint *= 1.0 - 0.28 * WET_GROUND / 100.0 * damp * rainy * smoothstep(0.80, 0.95, levels.y);
#endif
#if PUDDLES > 0
			float puddle = open > 0.0 ? puddleAt(world, open) : 0.0;
			paint *= 1.0 - 0.45 * puddle;
#else
			const float puddle = 0.0;
#endif
#if RELIEF > 0 && RESOURCE_MAPS == 0
			if (seen == NEAR && !isPlant && material < HAND) {
				normal = inRelief(normal, scene, away, data.y, luminance(color.rgb), vec2(viewWidth, viewHeight));
			}
#endif
#if AMBIENT_OCCLUSION > 0
			color.a *= seen == NEAR && material != HAND ? mix(1.0, openCorners(-view.z), CORNER_SHADE / 100.0) : 1.0;
#endif
			if (isEyeInWater == 1) {
				// Water dims the light of the sky far more than a real sea would
				levels.y = sqrt(levels.y);
			}
			float held = float(max(heldBlockLightValue, heldBlockLightValue2)) / 15.0;
#if COLORED_LIGHT > 0
			if (levels.x > 0.0 && seen == NEAR) {
				torchColor = torchColorAt(scene, normal);
			}
#endif
#if HELD_LIGHT > 0
#if COLORED_LIGHT > 0
			if (held - away / 15.0 > levels.x) {
				torchColor = colorOfHand(heldBlockLightValue >= heldBlockLightValue2 ? heldItemId : heldItemId2);
			}
#endif
			levels.x = max(levels.x, (held - away / 15.0) * HELD_LIGHT / 100.0);
#endif
#if TORCH_FLICKER > 0
			levels.x *= flicker(frameTimeCounter);
#endif
			vec3 straight = sunLight();
			float facing = facingSun(normal, light, material);
			float reached = 0.0;
			if (facing > 0.0 && (levels.y > 0.02 || !hasSkylight)) {
				reached = facing * cloudShadow(world, light, frameTimeCounter, rainStrength);
				if (seen == NEAR) {
#ifdef PIXEL_SHADOWS
					vec3 pixel = (floor(world * 16.0 + 0.002) + 0.5) / 16.0;
					vec3 place = mix(pixel, world, abs(unpackNormal(data.y))) - cameraPosition;
#else
					vec3 place = scene;
#endif
					reached *= sunAt(place, normal, facing, ditherAt(gl_FragCoord.xy, frameCounter));
				}
				// Beyond the shadow map only the light of the sky knows what is below a roof
				float below = hasSkylight ? smoothstep(0.55, 0.95, levels.y) : 1.0;
				if (isEyeInWater == 1) {
					reached *= caustics(world.xz + light.xz / light.y * world.y, frameTimeCounter, 4.0, away * 2.0 * gbufferProjectionInverse[1].y / viewHeight);
				}
				reached *= mix(1.0, below, seen == NEAR ? smoothstep(0.7 * shadowDistance, shadowDistance, away) : 1.0);
			}
#if SUN_RAYS > 1
			if (reached > 0.0 && seen == NEAR && insideVolume(scene) > 0.0) {
				straight *= throughGlass(scene, normal, light);
			}
#endif
			vec3 arrives = straight * reached + lightAround(normal, levels, color.a, skyLight(), straight, light);
#if RAY_LIGHT > 0
			vec4 rayed = rayedAt(ivec2(gl_FragCoord.xy), scene, normal);
			// What shines itself lies in its own light
			if (rayed.a > 0.0 && seen == NEAR && !shines(material)) {
				arrives = mix(arrives, straight * reached + lightOfRays(normal, levels, color.a, rayed.rgb), rayed.a * insideVolume(scene));
			}
#endif
#if LIGHTNING > 0
			if (isStruck()) {
				arrives += boltLight(scene, normal, hasSkylight ? openSky(levels.y) : 1.0) * color.a;
			}
#endif
			arrives *= leftInDark(levels);
			picture = paint * arrives;
#if LIGHT_LEVELS > 0
			if (seen == NEAR && normal.y > 0.9 && material < HAND && !isPlant && away < 40.0) {
				vec3 mark = lightLevel(world, unpack2(data.x));
				picture = mark.r < 0.0 ? picture : mix(picture, mark, 0.75 * smoothstep(40.0, 28.0, away));
			}
#endif
#if SHINE > 0 || PUDDLES > 0
			Gloss gloss = glossOf(material, paint);
#if RESOURCE_MAPS > 0
			if (data.w < 1.0) {
				gloss = glossOfMap(what.y, unpack2(data.w).x, paint);
			}
#endif
			vec3 up = normal;
			if (puddle > 0.0) {
				gloss = Gloss(mix(gloss.mirror, 0.03, puddle), mix(gloss.polish, 1.0, puddle), mix(gloss.tint, vec3(1.0), puddle));
				up = mix(normal, unpackNormal(data.y), puddle);
#if RIPPLES_OF_RAIN > 0
				up.xz += rings(world.xz * 1.7, frameTimeCounter) * 0.10 * rainStrength * puddle * RIPPLES_OF_RAIN / 100.0 * exp(-away / 24.0);
#endif
				up = normalize(up);
			}
			if (gloss.polish > 0.0) {
				// With all of its relief, polished stone would mirror something else in each of its pixels
				up = puddle > 0.0 ? up : normalize(mix(unpackNormal(data.y), normal, 0.2));
				vec3 towards = scene / away;
				float flat_ = square(square(1.0 - saturate(-dot(towards, up))));
				float mirror = min(gloss.mirror + (1.0 - gloss.mirror) * flat_ * gloss.polish, 1.0);
				vec3 bounced = reflect(towards, up);
				vec3 above = arrives * 0.30;
#if BLOCK_REFLECTIONS > 0
				// Walls mirror the ground when looked at from above. How bright it is follows from the sun
				vec3 ground = above + straight * saturate(light.y) * 0.12;
				vec3 air = skyAt(bounced, sun) + nightAt(bounced) * nightIs(sun) * (1.0 - rainStrength);
				above = mix(above, mix(ground, air, smoothstep(-0.16, 0.0, bounced.y)), openSky(levels.y));
#if RAY_MIRRORS > 1
				if (mirror > 0.03 && seen == NEAR) {
					vec4 around_ = mirroredAround(scene, normal, up, 0.07 * (1.0 - min(gloss.polish, 1.0)));
					above = mix(above, around_.rgb, around_.a * insideVolume(scene));
				}
#endif
#if BLOCK_REFLECTIONS == 2
				// Rays know more, except for creatures, and those only show up in what is smooth
				if (mirror > 0.04 && (RAY_MIRRORS < 2 || gloss.polish > 0.95)) {
					vec4 found = mirroredBefore(view, mat3(gbufferModelView) * bounced, ditherAt(gl_FragCoord.xy, frameCounter));
					above = mix(above, found.rgb, found.a);
				}
#endif
#endif
				float catches = saturate(dot(up, normalize(light - towards)));
				vec3 glint = straight * reached * mix(pow(catches, 60.0) * 0.9, pow(catches, 700.0) * 16.0, gloss.polish) * (0.15 + mirror);
				picture = mix(picture, above * gloss.tint, mirror) + glint * gloss.tint;
			}
#endif
			float bright = luminance(paint);
#if RESOURCE_MAPS > 0
			float glow = data.w < 1.0 ? unpack2(data.w).y : 0.0;
			picture += paint * glow * 5.0 * GLOW_OF_BLOCKS / 100.0;
			material = glow > 0.0 ? 0 : material;
#endif
			if (material == GLOWING || material == LAVA || material == FIRE) {
				picture += paint * (material == GLOWING ? 1.5 : 2.6) * (0.35 + bright) * GLOW_OF_BLOCKS / 100.0;
			} else if (material == HAND && held > 0.0) {
				// Whoever holds a torch sees its flame, the arm next to it is not that bright
				picture += paint * smoothstep(0.78, 0.96, max(color.r, max(color.g, color.b))) * 3.0 * held * GLOW_OF_BLOCKS / 100.0;
			} else if (material == GLOWING_SPOTS) {
				float hot = max(color.r, max(color.g, color.b));
				picture += paint * smoothstep(0.62, 0.95, hot) * 3.4 * GLOW_OF_BLOCKS / 100.0;
			}
#ifdef GLOWING_ORES
			if (material == ORE) {
				float strong = max(color.r, max(color.g, color.b)) - min(color.r, min(color.g, color.b));
				picture += paint * smoothstep(0.14, 0.40, strong) * 0.6 * GLOW_OF_BLOCKS / 100.0;
			}
#endif
		}
#if OUTLINES > 0
		if (seen == NEAR && material != HAND) {
			float line = outlineAt(-view.z, vec2(viewWidth, viewHeight));
			picture = OUTLINES == 1 ? picture * (1.0 - 0.85 * min(line, 1.0)) : picture * (1.0 + 2.0 * line);
		}
#endif
		if (isEyeInWater == 0) {
			picture = hazy(picture, scene, sun, rainStrength);
		}
	}
	// Whoever flies above the clouds sees them in front of the water. It is not there yet, so it puts them on top itself
	vec3 belowClouds = picture;
#if CLOUDS > 0
	vec3 direction = scene / away;
	float toClouds = cloudsAfter(direction, cameraPosition.y);
	if (hasSkylight && toClouds >= 0.0 && (seen == NOTHING || toClouds < away)) {
#if CLOUD_STYLE == 0
		vec4 cloud = blockClouds(direction, seen == NOTHING ? 1e5 : away, light, sun, 1.0 / (gbufferProjection[1].y * viewHeight * 0.5));
#else
		vec4 cloud = textureLod(colortex4, uv, 0.0);
#endif
		picture = picture * cloud.a + cloud.rgb;
	}
#endif
#if LIGHTNING > 0
	if (isStruck()) {
		picture += boltAir(scene / away, seen == NOTHING ? 1e4 : away);
	}
#endif
	float bow = hasSkylight && isEyeInWater == 0 ? rainbowNow(sun) : 0.0;
	if (bow > 0.0) {
		vec3 bands = rainbow(scene / away, sun) * bow * (seen == NOTHING ? 1.0 : 1.0 - exp(-square(away / 200.0)));
		// Its colors would drown in the bright rim of the sky
		picture = picture * (1.0 - 0.30 * saturate(bands.r + bands.g + bands.b)) + bands * sunLight() * 0.16;
	}
	// If the 0 is from a picture before, the first buffer is empty and nothing changes
	if (seen == NOTHING && data.w == 0.0) {
		picture = behindTags(picture, texelFetch(colortex0, ivec2(gl_FragCoord.xy), 0).rgb);
	}
	behindWater = seen != NOTHING && cameraPosition.y > CLOUD_LOW ? belowClouds : picture;
}
