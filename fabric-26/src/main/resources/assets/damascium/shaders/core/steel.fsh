#version 330
#extension GL_ARB_separate_shader_objects : require

// Damascus steel: flat layers, pushed down by hammer blows until they show as rings. A fresh blow glows and cools down.
uniform sampler2D Sampler0; // for each blow its place in units from the middle, depth 0..1, heat 0..1

layout(location = 0) in vec2 p;
layout(location = 1) in float opacity;
layout(location = 2) flat in int blowCount;

layout(location = 0) out vec4 fragColor;

const vec3 GROUND = vec3(0.0863);
const vec3 LAYER = vec3(0.4314, 0.1412, 0.0902);
const vec3 EMBER = vec3(0.7843, 0.2627, 0.1686);
const vec3 BRIGHT = vec3(1.0, 0.47, 0.35);

float noise(vec2 p) {
	vec2 cell = floor(p);
	vec2 f = p - cell;
	f = f * f * (3.0 - 2.0 * f);
	vec4 corners = fract(sin(vec4(0.0, 1.0, 57.0, 58.0) + dot(cell, vec2(1.0, 57.0))) * 43758.5453);
	return mix(mix(corners.x, corners.y, f.x), mix(corners.z, corners.w, f.x), f.y);
}

void main() {
	// Rolled steel is never perfectly even
	float height = p.y / 15.0 + 1.3 * noise(p / vec2(260.0, 90.0)) + 0.5 * noise(p / vec2(90.0, 34.0) + 7.0);
	float heat = 0.0;
	for (int i = 0; i < blowCount; i++) {
		vec4 blow = texelFetch(Sampler0, ivec2(i, 0), 0);
		vec2 away = (p - blow.xy) / vec2(1.25, 1.0);
		float dent = exp(-dot(away, away) / (2.0 * 58.0 * 58.0));
		height += 9.0 * blow.z * dent;
		heat = max(heat, blow.w * exp(-dot(away, away) / (2.0 * 80.0 * 80.0)));
	}
	float wave = abs(fract(height) - 0.5);
	float softness = fwidth(height);
	float line = 1.0 - smoothstep(0.09, 0.09 + max(softness, 0.02), wave);
	line *= 1.0 - smoothstep(0.35, 0.8, softness);
	vec3 steel = mix(GROUND, LAYER, line);
	vec3 glowing = mix(GROUND + EMBER * 0.22 * heat, mix(EMBER, BRIGHT, smoothstep(0.55, 1.0, heat)), line);
	fragColor = vec4(mix(steel, glowing, smoothstep(0.0, 0.5, heat)), opacity);
}
