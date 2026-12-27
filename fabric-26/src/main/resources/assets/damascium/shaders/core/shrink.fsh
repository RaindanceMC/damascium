#version 330
#extension GL_ARB_separate_shader_objects : require

// Half the width, slightly blurred
uniform sampler2D Picture;
#include "blur.glsl"

layout(location = 0) out vec4 color;

void main() {
	vec2 pixel = 1.0 / vec2(textureSize(Picture, 0));
	color = vec4(shrunk(Picture, gl_FragCoord.xy * 2.0 * pixel, pixel), 1.0);
}
