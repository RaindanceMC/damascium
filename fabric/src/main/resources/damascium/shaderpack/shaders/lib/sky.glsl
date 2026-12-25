// prepare.fsh writes the sky into a small picture. Along x is the angle to the sun, seen from above, along y the height, which starts below the horizon
// where the world ends too early. The two lowest lines hold how bright the light is that comes from there
uniform sampler2D colortex7;

const vec2 SKY_SIZE = vec2(128.0, 66.0);

vec2 skyPlace(vec3 direction, vec3 sun) {
	float around = dot(normalize(direction.xz + 1e-5), normalize(sun.xz + 1e-5));
	float height = (degrees(asin(clamp(direction.y, -1.0, 1.0))) - SKY_LOW) / (90.0 - SKY_LOW);
	return (vec2(acos(clamp(around, -1.0, 1.0)) / PI * 127.0, 2.0 + sqrt(max(height, 0.0)) * 63.0) + 0.5) / SKY_SIZE;
}

vec3 skyAt(vec3 direction, vec3 sun) {
	return textureLod(colortex7, skyPlace(direction, sun), 0.0).rgb;
}

// Straight from the sun or the moon
vec3 sunLight() {
	return texelFetch(colortex7, ivec2(0, 0), 0).rgb;
}

const vec3 CLOUD_COLOR = vec3(CLOUD_RED, CLOUD_GREEN, CLOUD_BLUE) / 100.0;

// As it arrives at the clouds, which still see the sun when it is gone down here
vec3 cloudLight() {
	return texelFetch(colortex7, ivec2(2, 0), 0).rgb * CLOUD_COLOR;
}

// 1 if the player sees in the dark, thanks to a potion, a mod or a resource pack. Otherwise 0
float brightestDark() {
	return texelFetch(colortex7, ivec2(3, 0), 0).r;
}

// What the sky gives to clouds. Down here eyes get used to the night, up there it stays dark
vec3 cloudSky() {
	return texelFetch(colortex7, ivec2(4, 0), 0).rgb * CLOUD_COLOR;
}

// From all of the sky together
vec3 skyLight() {
	return texelFetch(colortex7, ivec2(1, 0), 0).rgb;
}
