// The light of the sky and what is in the air. See docs/proof/atmosphere.md
// Where the sun or the moon is, what its light adds, and what is left without it
uniform vec3 SunAt;
uniform vec3 SunColor;
uniform vec3 ShadeColor;
// How dark the shadow of a cloud is
uniform float CloudDark;
// The color of the air in front of the sun, and how much of it there is per block
uniform vec4 Glow;

// sky: how much of the sky is there, and how much of a cloud in front of the sun
vec3 underSky(vec3 color, vec3 normal, vec2 sky) {
	// Plants stand in the light like the ground they grow on
	vec3 size = abs(normal);
	float side = max(size.x, max(size.y, size.z));
	float lit = max(dot(side < 0.95 ? vec3(0.0, 1.0, 0.0) : normal, SunAt), 0.0) * (1.0 - sky.y);
	return color * mix(vec3(1.0), (ShadeColor + SunColor * lit) * (1.0 - CloudDark * sky.y), sky.x);
}

float towardsSun(vec3 direction) {
	float towards = max(dot(direction, SunAt), 0.0);
	towards *= towards;
	towards *= towards;
	return towards * towards;
}

vec3 throughAir(vec3 color, vec3 from, vec3 fog) {
	float away = length(from);
	return mix(color, fog + Glow.rgb * towardsSun(from / away), 1.0 - exp(-away * Glow.a));
}
