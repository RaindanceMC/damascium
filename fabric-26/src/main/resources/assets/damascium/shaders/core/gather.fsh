#version 330
#extension GL_ARB_separate_shader_objects : require

// What shines in the picture, with a quarter of its width
uniform sampler2D Picture;
uniform sampler2D Depth;
#include "mood.glsl"
#include "shining.glsl"

layout(location = 0) out vec4 color;

vec3 shiningAt(vec2 place) {
	return shining(texture(Picture, place).rgb, texture(Depth, place).r == float(SKY), Day);
}

void main() {
	vec2 pixel = 1.0 / vec2(textureSize(Picture, 0));
	vec2 place = gl_FragCoord.xy * 4.0 * pixel;
	color = vec4(0.25 * (shiningAt(place - pixel) + shiningAt(place + vec2(pixel.x, -pixel.y))
		+ shiningAt(place + vec2(-pixel.x, pixel.y)) + shiningAt(place + pixel)), 1.0);
}
