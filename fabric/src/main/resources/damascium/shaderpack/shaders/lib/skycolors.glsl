// The colors of the sky as they were measured, and what the options make of them
// The sky over the distance from the sun, the height above the horizon and the height of the sun. Measured, see docs/PACKS.md
uniform sampler3D skyColors;
uniform float thunderStrength;
uniform int moonPhase;

const vec3 DAWN_AIR = vec3(DAWN_AIR_RED, DAWN_AIR_GREEN, DAWN_AIR_BLUE) / 100.0;
const vec3 NOON_AIR = vec3(NOON_AIR_RED, NOON_AIR_GREEN, NOON_AIR_BLUE) / 100.0;
const vec3 NIGHT_AIR = vec3(NIGHT_AIR_RED, NIGHT_AIR_GREEN, NIGHT_AIR_BLUE) / 100.0;
const vec3 RAIN_AIR = vec3(RAIN_AIR_RED, RAIN_AIR_GREEN, RAIN_AIR_BLUE) / 100.0;

// What the player has chosen for this time of the day
vec3 chosen(vec3 dawn, vec3 noon, vec3 night, vec3 rain, vec3 sun) {
	vec3 day = mix(noon, dawn, smoothstep(0.58, 0.12, abs(sun.y)));
	return mix(mix(day, night, nightIs(sun)), rain, rainStrength);
}

const vec3 COLORS_SIZE = vec3(24.0);

vec3 colorAt(float beside, float high, float sunHigh) {
	vec3 place = vec3(pow(beside / 180.0, 1.0 / 1.5), sqrt((high - SKY_LOW) / (90.0 - SKY_LOW)), 0.5 + 0.5 * sign(sunHigh) * sqrt(abs(sunHigh) / 90.0));
	vec3 root = texture(skyColors, (place * (COLORS_SIZE - 1.0) + 0.5) / COLORS_SIZE).rgb;
	return root * root;
}

// As the player sees it
vec3 seenSky(vec3 direction, vec3 sun) {
	float beside = degrees(acos(clamp(dot(direction, sun), -1.0, 1.0)));
	float high = max(degrees(asin(clamp(direction.y, -1.0, 1.0))), SKY_LOW);
	float sunHigh = degrees(asin(clamp(sun.y, -1.0, 1.0)));
	vec3 clear = colorAt(beside, high, sunHigh);
#if SUN_GLOW != 100
	vec3 calm = colorAt(max(beside, 100.0), high, sunHigh);
	clear = max(calm + (clear - calm) * SUN_GLOW / 100.0, 0.0);
#endif
	float colorful = mix(mix(float(BLUE_SKY), float(WARMTH), smoothstep(0.58, 0.12, abs(sun.y))) / 100.0, 1.0, nightIs(sun));
	clear = max(mix(vec3(luminance(clear)), clear, colorful), 0.0);
	clear *= mix(1.0, NIGHT_BRIGHTNESS / 100.0 * (0.5 + 0.125 * abs(4.0 - float(moonPhase))), nightIs(sun));
	float low = square(1.0 - saturate(direction.y));
	vec3 grey = luminance(clear) * mix(vec3(1.12, 1.13, 1.20), vec3(0.50, 0.49, 0.53), low) * (1.0 - 0.45 * thunderStrength);
	return mix(clear, grey, rainStrength * 0.92) * SKY_BRIGHTNESS / 100.0 * chosen(DAWN_AIR, NOON_AIR, NIGHT_AIR, RAIN_AIR, sun);
}
