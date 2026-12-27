#version 330
#extension GL_ARB_separate_shader_objects : require

// Twice the width, blurred, to be added to what is there
uniform sampler2D Picture;
#include "blur.glsl"

layout(location = 0) out vec4 color;

void main() {
	vec2 pixel = 1.0 / vec2(textureSize(Picture, 0));
	color = vec4(spread(Picture, gl_FragCoord.xy * 0.5 * pixel, pixel), 1.0);
}
