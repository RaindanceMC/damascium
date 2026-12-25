// What is behind the air: sun, moon and stars, northern lights, and the rainbow in front of it
#include "/lib/night.glsl"
#include "/lib/skycolors.glsl"

uniform float damp;
uniform sampler2D moonPhases;

vec3 stars(vec3 star, float time, float amount) {
	vec3 size = abs(star);
	vec2 side = size.x > size.y && size.x > size.z ? star.yz / size.x : size.y > size.z ? star.xz / size.y + 7.0 : star.xy / size.z + 17.0;
	vec2 cell = floor(side * 90.0);
	float often = 0.0075 * amount / 100.0;
	if (random(cell) > often) {
		return vec3(0.0);
	}
	vec2 off = fract(side * 90.0) - 0.5 - 0.4 * (vec2(random(cell + 3.1), random(cell + 5.7)) - 0.5);
	float bright = square(square(random(cell + 9.3))) * 2.6 + 0.16;
	bright *= 1.0 - STAR_TWINKLE / 200.0 * (1.0 + sin(time * (2.0 + 5.0 * random(cell + 2.3)) + 40.0 * random(cell + 4.9)));
	return mix(vec3(0.92, 0.88, 0.94), vec3(0.62, 0.76, 1.0), random(cell + 1.7)) * bright * smoothstep(0.42, 0.12, length(off));
}

#if SHOOTING_STARS > 0
vec3 shootingStar(vec3 direction, float time) {
	const float EVERY = 60.0 / float(SHOOTING_STARS);
	float number = floor(time / EVERY);
	// Each falls at another moment of its turn, and for less than a second
	float since = (time / EVERY - number) * EVERY - random(number + 0.1) * max(EVERY - 1.2, 0.0);
	if (since < 0.0 || since > 1.1) {
		return vec3(0.0);
	}
	float around = random(number + 0.3) * 2.0 * PI;
	float aside = around + (random(number + 0.6) - 0.5) * 1.6;
	vec3 from = normalize(vec3(cos(around), 0.55 + 0.7 * random(number + 0.8), sin(around)));
	vec3 to = normalize(from + vec3(cos(aside), -0.55, sin(aside)) * 0.35);
	vec3 head = mix(from, to, min(since / 0.75, 1.0));
	vec3 tail = mix(from, to, max(since - 0.30, 0.0) / 0.75);
	vec3 line = head - tail;
	float along = saturate(dot(direction - tail, line) / max(dot(line, line), 1e-6));
	float beside = length(direction - tail - line * along);
	return vec3(0.80, 0.90, 1.0) * smoothstep(0.0024, 0.0004, beside) * square(along) * smoothstep(1.1, 0.7, since) * 2.2;
}
#endif

// 0 in the middle of sun or moon, 1 at the edge
float discAt(vec2 beside, float size) {
	beside /= 0.0774 * size / 100.0;
	return SUN_SHAPE == 0 ? length(beside) : max(abs(beside.x), abs(beside.y));
}

#if SUN_SHAPE == 1
// The picture of the game or of a resource pack: four phases beside each other in two rows, the moon fills the middle quarter of each
vec3 moon(vec2 beside, float edge) {
	vec2 at = beside / (0.0500 * MOON_SIZE / 100.0) * vec2(0.125, -0.125) + 0.5;
	vec3 paint = textureLod(moonPhases, (vec2(moonPhase % 4, moonPhase / 4) + at) / vec2(4.0, 2.0), 0.0).rgb;
	return toLight(paint) * vec3(0.90, 0.96, 1.06) * 4.2;
}
#else
vec3 moon(vec2 beside, float edge) {
	vec2 at = beside / (0.0500 * MOON_SIZE / 100.0);
	// The sun shines on this ball from another side each night
	float turn = float(moonPhase) / 8.0 * 2.0 * PI;
	vec3 ball = vec3(at, sqrt(max(1.0 - dot(at, at), 0.0)));
	float lit = smoothstep(-0.06, 0.22, dot(ball, vec3(sin(turn), 0.0, cos(turn)))) * 0.97 + 0.03;
	float grey = 0.62 + 0.50 * textureLod(clouds, at * 0.17 + 0.3, 0.0).r;
	return vec3(0.80, 0.88, 1.0) * grey * lit * smoothstep(1.06, 0.96, edge) * 0.9;
}
#endif

// How bright it is right now. It stands opposite the sun, so a high one leaves nothing of it above the ground
float rainbowNow(vec3 sun) {
#if RAINBOW == 0
	return 0.0;
#else
	float when = RAINBOW == 1 ? saturate((damp - rainStrength) * 2.2) : 1.0 - rainStrength;
	return when * smoothstep(0.02, 0.12, sun.y) * smoothstep(0.75, 0.45, sun.y) * RAINBOW_STRENGTH / 100.0;
#endif
}

vec3 rainbow(vec3 direction, vec3 sun) {
	float angle = degrees(acos(clamp(-dot(direction, sun), -1.0, 1.0)));
	// Violet inside and red outside, the second bow the other way round
	float first = (angle - 39.6) / 3.2;
	float second = (54.0 - angle) / 4.2;
	float at = first < 1.2 ? first : second;
	vec3 colors = saturate(1.0 - square(3.2 * (at - 0.80)) * vec3(1.0, 0.0, 0.0) - square(3.4 * (at - 0.50)) * vec3(0.0, 1.0, 0.0)
		- square(3.6 * (at - 0.24)) * vec3(0.0, 0.0, 1.0));
	// Between the two bows it is a bit darker than inside of the first
	return colors * (first < 1.2 ? 1.0 : 0.28) + 0.06 * smoothstep(1.0, 0.0, first) * smoothstep(-9.0, 0.0, first);
}

vec3 heaven(vec3 direction, vec3 sun, float time) {
	vec3 light = skyAt(direction, sun);
	if (!hasSkylight) {
		return hasCeiling ? light : light + stars(direction, time, float(END_STARS)) * 0.7 + nightAt(vec3(direction.x, abs(direction.y), direction.z));
	}
	float clear = 1.0 - rainStrength;
	float isUp = smoothstep(-0.02, 0.05, direction.y);
	float night = nightIs(sun) * clear * isUp;
	vec3 star = toStars(direction, sun);
	// The small picture of the sky is too coarse for the shine around sun and moon
	float shining = smoothstep(0.80, 0.92, abs(star.x));
	if (shining > 0.0) {
		light = mix(light, seenSky(direction, sun), shining);
	}
	// The brightest stars are there before the sun is gone
	float starry = smoothstep(0.24, -0.02, sun.y) * clear * smoothstep(0.0, 0.22, direction.y);
	if (starry > 0.0) {
#if AURORA > 0
		light += nightAt(direction) * night;
#endif
#if STARS > 0
		light += stars(star, time, float(STARS)) * starry * 0.95 * STAR_BRIGHTNESS / 100.0;
#endif
#if SHOOTING_STARS > 0
		light += shootingStar(direction, time) * night;
#endif
	}
	if (star.x > 0.0) {
		// Below the horizon only a bit of it glows through the air
		vec3 disc = (sunLight() + vec3(0.40, 0.30, 0.12)) * mix(vec3(0.115, 0.062, 0.016), vec3(1.0), smoothstep(-0.09, 0.0, sun.y));
		float edge = discAt(star.yz / star.x, float(SUN_SIZE));
		// The wide rim is lost in the shine of a high sun
		vec3 rim = mix(vec3(0.75, 0.60, 0.20), vec3(4.0), smoothstep(0.08, 0.60, sun.y));
		light += disc * (smoothstep(0.79, 0.75, edge) * 9.0 + smoothstep(1.02, 0.98, edge) * rim) * clear * smoothstep(-0.076, -0.050, direction.y);
	} else if (night > 0.0) {
		float edge = discAt(star.yz / star.x, float(MOON_SIZE) * 0.0500 / 0.0774);
		light += vec3(0.60, 0.74, 1.0) * 0.075 * exp(-max(edge - 1.0, 0.0) * 2.6) * night * float(MOON_SIZE > 0);
		if (edge < 1.1) {
			light += moon(star.yz / -star.x, edge) * smoothstep(1.03, 0.98, edge) * night;
		}
	}
	return light;
}
