#version 330
#extension GL_ARB_separate_shader_objects : require

// A picture of the world. Stars and glowing things leave holes in its alpha.
uniform sampler2D Sampler0;

layout(location = 0) in vec2 place;
layout(location = 1) flat in vec3 shade;

layout(location = 0) out vec4 fragColor;

void main() {
	fragColor = vec4(texture(Sampler0, place).rgb * shade, 1.0);
}
