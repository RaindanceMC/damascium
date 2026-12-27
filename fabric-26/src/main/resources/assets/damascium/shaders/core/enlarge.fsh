#version 330
#extension GL_ARB_separate_shader_objects : require

// Enlarges the picture of the world along a Catmull-Rom curve, which keeps edges crisp where a plain mix of neighbours
// smears them. Five reads between the texels stand for twelve texels, the four corners would weigh next to nothing.
uniform sampler2D Picture;

layout(location = 0) in vec2 at;

layout(location = 0) out vec4 color;

vec3 lowest;
vec3 highest;

vec3 read(vec2 place) {
	vec3 found = texture(Picture, place).rgb;
	lowest = min(lowest, found);
	highest = max(highest, found);
	return found;
}

void main() {
	vec2 size = vec2(textureSize(Picture, 0));
	vec2 place = at * size;
	vec2 texel = floor(place - 0.5) + 0.5;
	vec2 f = place - texel;
	vec2 before = f * (-0.5 + f * (1.0 - 0.5 * f));
	vec2 second = f * (0.5 + f * (2.0 - 1.5 * f));
	vec2 middle = 1.0 + f * f * (-2.5 + 1.5 * f) + second;
	vec2 after = f * f * (-0.5 + 0.5 * f);
	vec2 from = (texel - 1.0) / size;
	vec2 between = (texel + second / middle) / size;
	vec2 to = (texel + 2.0) / size;
	lowest = vec3(1.0);
	highest = vec3(0.0);
	vec3 sum = read(between) * (middle.x * middle.y)
		+ read(vec2(between.x, from.y)) * (middle.x * before.y)
		+ read(vec2(from.x, between.y)) * (before.x * middle.y)
		+ read(vec2(to.x, between.y)) * (after.x * middle.y)
		+ read(vec2(between.x, to.y)) * (middle.x * after.y);
	float weights = middle.x * middle.y + middle.x * (before.y + after.y) + middle.y * (before.x + after.x);
	// Without the limits, dark leaves would get a bright edge in front of the sky
	color = vec4(clamp(sum / weights, lowest, highest), 1.0);
}
