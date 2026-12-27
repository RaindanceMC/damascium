// The light of the sky and what is in the air. Asks for mood.glsl. See docs/proof/atmosphere.md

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
