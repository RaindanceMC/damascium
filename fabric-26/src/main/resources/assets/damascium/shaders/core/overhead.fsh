#version 330
#extension GL_ARB_separate_shader_objects : require

#include "mood.glsl"
#include "overhead.glsl"

layout(location = 0) in vec3 direction;

layout(location = 0) out vec4 color;

void main() {
	color = vec4(lightAbove(normalize(direction), gl_FragCoord.xy), 0.0);
}
