// Colors what is see-through, see lib/clear.vsh
#include "/lib/common.glsl"
#include "/lib/targets.glsl"
#define BEHIND_WATER
#include "/lib/space.glsl"
#include "/lib/sky.glsl"
#include "/lib/shadow.glsl"
#include "/lib/clouds.glsl"
#if CLOUDS > 0 && !defined FALLS
#define BELOW_CLOUDS
#endif

uniform sampler2D gtexture;
uniform sampler2D depthtex1;
uniform float alphaTestRef;
uniform vec4 entityColor;
uniform vec3 shadowLightPosition;
uniform vec3 sunPosition;
uniform vec3 cameraPosition;
uniform float frameTimeCounter;
uniform float rainStrength;
uniform int frameCounter;
uniform int isEyeInWater;
uniform float viewWidth;
uniform float viewHeight;
uniform bool hasSkylight;
uniform bool hasCeiling;

#include "/lib/light.glsl"
#include "/lib/haze.glsl"
#if LIGHTNING > 0
#include "/lib/storm.glsl"
#endif
#ifdef VOXELS
#include "/lib/glow.glsl"
#endif

in vec4 tint;
in vec4 place;
in vec3 scene;
flat in vec3 normal;
flat in int material;
#ifdef TERRAIN
flat in int isFalling;
#endif

#if defined TERRAIN || defined DISTANT
#define HAS_WATER
uniform mat4 gbufferModelView;
#ifdef DISTANT_HORIZONS
uniform mat4 dhProjection;
#endif
#include "/lib/water.glsl"
#include "/lib/night.glsl"
#include "/lib/mirror.glsl"
#endif
#if RAY_MIRRORS > 0 && defined TERRAIN
#include "/lib/rays.glsl"
#include "/lib/arriving.glsl"
#include "/lib/worldmirror.glsl"
#endif

/* RENDERTARGETS: 2 */
layout(location = 0) out vec4 picture;

vec3 sun;
vec3 light;
vec3 straight;
vec3 around;
float dither;

// Slope is that of waves
float reachedBy(vec3 from, float facing, vec2 slope) {
	float reached = cloudShadow(from + cameraPosition, light, frameTimeCounter, rainStrength);
#ifdef HAS_WATER
	reached = material == WATER ? mix(1.0, reached, CLOUD_SHADE_WATER / 100.0) : reached;
#endif
	float open = hasSkylight ? smoothstep(0.55, 0.95, place.w) : 1.0;
#ifdef DISTANT
	return reached * open;
#else
	float seen = material == WATER ? sunOnWater(from, slope, light.y, dither) : sunAt(from, normal, facing, dither);
	return reached * seen * mix(1.0, open, smoothstep(0.7 * shadowDistance, shadowDistance, length(from)));
#endif
}

#ifdef HAS_WATER
vec4 water() {
	float away = length(scene);
	vec3 towards = scene / away;
	vec3 world = scene + cameraPosition;
	bool isBelow = isEyeInWater == 1;
	// Between what a pixel covers along its short and its long side, so that far waves neither flicker nor vanish
	float wide = away * 2.0 / (gbufferProjection[1].y * viewHeight) / sqrt(max(abs(dot(normal, towards)), 0.01));
	Wave wave = waveAt(world.xz + world.y * 0.37, frameTimeCounter, away, wide, rainStrength);
#if RINGS > 0 && !defined DISTANT
	vec3 rings = ringsAt(scene.xz, wide);
	wave.slope += rings.xy;
	wave.height += rings.z * 3.0;
#endif
	vec3 up = normal;
	if (abs(normal.y) > 0.5) {
		up = normalize(vec3(-wave.slope.x, 1.0, -wave.slope.y)) * (isBelow ? -1.0 : 1.0);
		// Never turned away from the eye
		up = normalize(up - towards * max(dot(up, towards) * 1.02, 0.0));
	} else {
		up = normalize(normal + vec3(wave.slope.x, 0.0, wave.slope.y) * 0.3);
	}
	float reached = place.w > 0.02 ? reachedBy(scene, 1.0, wave.slope) : 0.0;
	float open = openSky(place.w);

	// What lies below, bent by the waves
	vec2 uv = gl_FragCoord.xy / vec2(viewWidth, viewHeight);
	vec2 aside = (mat3(gbufferModelView) * vec3(wave.slope.x, 0.0, wave.slope.y)).xy * 0.55 * REFRACTION / 100.0 / (1.0 + away * 0.10);
	vec3 view;
	vec2 bent = uv + aside;
	int seen = seenAt(bent, depthtex1, 1.0, view);
	if (length(view) < away) {
		bent = uv;
		seen = seenAt(uv, depthtex1, 1.0, view);
	}
	vec3 below = textureLod(colortex6, bent, 0.0).rgb;
	float way = seen == NOTHING ? 60.0 : max(length(view) - away, 0.0);
#ifdef TERRAIN
	// So full of bubbles that nobody sees far through it
	bool falls = isFalling != 0 && abs(normal.y) < 0.5;
	way = falls ? max(way, 16.0) : way;
#endif
	vec3 ground = scene + towards * way;
	float deep = max(scene.y - ground.y, 0.0);

	vec3 mirroredWay = reflect(towards, up);
	// Sun and moon are no points. What counts is a spot of them next to where the look goes on, so that their image is as wide as they are
	float disc = 0.105 / 100.0 * (sun.y < 0.0 ? MOON_SIZE * 0.65 : float(SUN_SIZE));
	vec3 beside = mirroredWay - light * dot(mirroredWay, light);
	float off = max(length(beside), 1e-4);
	vec3 spot = normalize(light + beside / off * disc * (1.0 - exp(-off / disc)));
	float facing = saturate(-dot(towards, up));
	float mirror = min((0.05 + 0.95 * square(square(1.0 - facing))) * MIRROR_STRENGTH / 100.0, 1.0);
	vec3 lit = (straight * reached * (0.35 + 0.65 * light.y) + around * open * 1.2) + LEAST_LIGHT + torchColor * torchLight(place.z) * 0.4;
#if LIGHTNING > 0
	lit += isStruck() ? boltLight(scene, vec3(0.0, 1.0, 0.0), open) : vec3(0.0);
#endif
	lit = max(lit, vec3(brightestDark())) * leftInDark(place.zw);
	vec3 color;
	if (isBelow) {
		// Straight up there is a window to the sky, whose rim the waves tear apart. Flat looks only see the water again
		float bend = 1.0 - square(1.33) * (1.0 - facing * facing);
		mirror = bend < 0.0 ? 1.0 : saturate(mirror + 0.85 * smoothstep(0.30, 0.0, bend));
		vec3 outside = refract(towards, up, 1.33);
		below += straight * reached * pow(saturate(dot(outside, light)), 220.0) * 1.6 * GLINT / 100.0;
		vec3 again = WATER_COLOR * lit * (1.3 + 2.6 * square(saturate(1.0 + mirroredWay.y)));
		color = mix(below, again, mirror);
		return vec4(color, 1.0);
	}
	vec3 left = throughWater(way);
	// The ground is lit as if it lay in the open, so its light still has to come down through the water
	below *= left * throughWater(deep);
	if (reached > 0.0 && luminance(below) > 0.002) {
		below *= mix(1.0, caustics(ground.xz + cameraPosition.xz, frameTimeCounter, deep, wide), reached);
	}
	// Light goes down before it comes back up
	vec3 own = WATER_COLOR * mix(vec3(1.0), tint.rgb * 2.0, BIOME_WATER / 100.0);
#ifdef TERRAIN
	if (falls) {
		// The game has water that runs down in its textures already, and so does every resource pack
		float streak = texture(gtexture, place.xy).g / max(textureLod(gtexture, place.xy, 4.0).g, 0.05);
		own *= 0.5 * mix(1.0, min(square(square(streak)), 6.0), WATERFALLS / 100.0);
	}
#endif
	// Light shines through crests, and troughs lie in the dark
	own *= clamp(1.0 + 0.14 * wave.height * WAVES / 100.0, 0.6, 1.5);
	vec3 scattered = own * lit * (1.0 - left);
	color = below + scattered;

	mirroredWay.y = abs(mirroredWay.y);
	vec3 above = skyAt(mirroredWay, sun);
#if AURORA > 0
	float night = nightIs(sun) * (1.0 - rainStrength);
	if (night > 0.0) {
		above += nightAt(mirroredWay) * night;
	}
#endif
#if LIGHTNING > 0
	above += isStruck() ? boltAir(mirroredWay, 1e4) : vec3(0.0);
#endif
	above *= mix(0.25, 1.0, open) * smoothstep(0.0, 0.5, place.w);
#if REFLECTIONS > 1
	// Where next to nothing is mirrored, nobody misses it
	if (mirror > 0.045) {
#if RAY_MIRRORS > 0 && defined TERRAIN
		vec4 around_ = worldMirrored(scene, normal, mirroredWay);
		above = mix(above, around_.rgb, around_.a * insideVolume(scene));
#endif
		vec2 at;
		float there;
		float sure = mirrorSearch(mat3(gbufferModelView) * scene, mat3(gbufferModelView) * mirroredWay, dither, at, there);
		above = mix(above, textureLod(colortex6, at, 0.0).rgb, sure);
	}
#endif
	// The sun is a small spot, but on water a whole street
	vec3 half_ = normalize(spot - towards);
	// Whoever looks down on it sees each wave on its own, and the sun torn apart by them
	float steep = smoothstep(0.35, 0.80, facing);
	float near = saturate(dot(up, half_));
	float glint = pow(near, mix(280.0, 1600.0, steep)) * 6.0 + pow(near, mix(50.0, 160.0, steep)) * mix(0.9, 0.5, steep);
	vec3 shine = straight * reached * glint * (0.05 + mirror) * GLINT / 100.0 * (abs(normal.y) > 0.5 ? 1.0 : 0.10);
	color = mix(color, above, mirror) + shine;
#if WATER_TEXTURE > 0 && defined TERRAIN
	// A thin layer of what the resource pack draws on water, as far as it can be told apart
	float drawn = texture(gtexture, place.xy).g - textureLod(gtexture, place.xy, 4.0).g;
	color *= falls ? 1.0 : 1.0 + drawn * 2.6 * WATER_TEXTURE / 100.0 / (1.0 + square(away / 90.0));
#endif

#if FOAM > 0
	// Where waves break, and in a seam along the shore that comes and goes
	float crest = smoothstep(1.25, 2.6, wave.breaking + 0.4 * wave.height + 0.5 * rainStrength) * exp(-away / 400.0);
	float shore = seen == NOTHING ? 0.0 : saturate(1.0 - deep / 0.9);
	shore *= 0.62 + 0.38 * sin(deep * 7.0 - frameTimeCounter * 1.1 + wave.height * 2.0);
	float foam = max(crest * 0.85, shore) * FOAM / 100.0;
	if (normal.y > 0.5 && foam > 0.02) {
		float size = log2(wide * 512.0 * 0.12);
		vec2 drift = wave.slope * 0.6 + frameTimeCounter * vec2(0.004, 0.003);
		float web = textureLod(clouds, world.xz * 0.12 + drift, size).a;
		vec3 white = vec3(0.86, 0.92, 0.95) * (straight * reached * light.y * 0.8 + around * open);
		color = mix(color, white, smoothstep(1.0 - foam, 1.45 - 0.45 * foam, web) * 0.85);
	}
#endif
	// What lies below already has the air in front of it
	float air = max(hazeAt(away, rainStrength, sun), endAt(scene));
	float ownAir = 1.0 - luminance(left) * (1.0 - mirror) * 0.8;
	vec3 airColor = skyAt(towards, sun);
#if MORNING_MIST > 0
	color = mix(color, airColor * 0.92, mistAt(scene, away, sun) * ownAir);
#endif
	color = mix(color, airColor, air * ownAir);
#if LIGHTNING > 0
	color += isStruck() ? boltAir(towards, away) * ownAir : vec3(0.0);
#endif
	return vec4(color, 1.0);
}
#endif

#ifdef BELOW_CLOUDS
#if CLOUD_STYLE == 0
#include "/lib/blocks.glsl"
#else
uniform sampler2D colortex4;
#endif

// The clouds of deferred1.fsh are below this by now
vec3 belowClouds(vec3 color) {
	float away = length(scene);
	float toClouds = cloudsAfter(scene / away, cameraPosition.y);
	if (!hasSkylight || cameraPosition.y <= CLOUD_LOW || toClouds < 0.0 || toClouds >= away) {
		return color;
	}
#if CLOUD_STYLE == 0
	vec4 cloud = blockClouds(scene / away, away, light, sun, 2.0 * gbufferProjectionInverse[1].y / viewHeight);
#else
	vec4 cloud = textureLod(colortex4, gl_FragCoord.xy / vec2(viewWidth, viewHeight), 0.0);
#endif
	return color * cloud.a + cloud.rgb;
}
#endif

void main() {
	sun = normalize(mat3(gbufferModelViewInverse) * sunPosition);
	light = normalize(mat3(gbufferModelViewInverse) * shadowLightPosition);
	straight = sunLight();
	around = skyLight();
	dither = ditherAt(gl_FragCoord.xy, frameCounter);
#if COLORED_LIGHT > 0 && !defined DISTANT
	torchColor = place.z > 0.0 ? torchColorAt(scene, normal) : TORCH;
#endif
#ifdef DISTANT
	// Where chunks are drawn, theirs is there already
	if (texelFetch(depthtex0, ivec2(gl_FragCoord.xy), 0).r < 1.0) {
		discard;
	}
	vec4 color = vec4(tint.rgb, tint.a);
#else
	vec4 color = texture(gtexture, place.xy) * vec4(tint.rgb, 1.0);
#ifndef TERRAIN
	color.a *= tint.a;
	color.rgb = mix(color.rgb, entityColor.rgb, entityColor.a);
#endif
	if (color.a < max(alphaTestRef, 0.004)) {
		discard;
	}
#ifdef FALLS
	// Drops are clear and only catch some light. Snow stays white
	bool isRain = color.b > color.r * 1.3;
	color = isRain ? vec4(0.62, 0.70, 0.80, color.a * 0.26) : color;
	color.a = min(color.a * RAIN_VISIBILITY / 100.0, 1.0);
#endif
#endif
#ifdef HAS_WATER
	if (material == WATER) {
		picture = water();
#ifdef BELOW_CLOUDS
		picture.rgb = belowClouds(picture.rgb);
#endif
		return;
	}
#endif
	vec3 paint = toLight(color.rgb);
#ifdef SHINES
	vec3 result = paint * 2.2;
#else
	float facing = max(dot(normal, light), 0.0);
#ifdef ROUND
	facing = 0.6;
#endif
	float reached = facing > 0.0 && (place.w > 0.02 || !hasSkylight) ? facing * reachedBy(scene, facing, vec2(0.0)) : 0.0;
	vec3 arrives = straight * reached + lightAround(normal, place.zw, 1.0, around, straight, light);
#if LIGHTNING > 0
	arrives += isStruck() ? boltLight(scene, normal, hasSkylight ? openSky(place.w) : 1.0) : vec3(0.0);
#endif
	vec3 result = paint * arrives * leftInDark(place.zw);
#endif
#if RAY_MIRRORS > 0 && defined TERRAIN
	if (material == GLASS || material == ICE) {
		vec3 towards = normalize(scene);
		vec3 side = dot(normal, towards) > 0.0 ? -normal : normal;
		float share = 0.05 + 0.95 * pow(1.0 - saturate(-dot(towards, side)), 5.0);
		vec3 direction = reflect(towards, side);
		vec4 found = worldMirrored(scene, side, direction);
		vec3 mirror = mix(skyBehind(scene, direction, sun) * float(hasSkylight), found.rgb, found.a);
		share *= insideVolume(scene);
		// As one layer over what shines through
		result = mix(result * color.a, mirror, share) / max(mix(color.a, 1.0, share), 0.01);
		color.a = mix(color.a, 1.0, share);
	}
#endif
	if (isEyeInWater == 0) {
		result = hazy(result, scene, sun, rainStrength);
	}
#if LIGHTNING > 0
	result += isStruck() ? boltAir(normalize(scene), length(scene)) : vec3(0.0);
#endif
#ifdef BELOW_CLOUDS
	result = belowClouds(result);
#endif
	picture = vec4(result, color.a);
}
