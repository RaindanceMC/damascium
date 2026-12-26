#version 330 compatibility
// The shine of enchantments comes on top of the color below it, which gets its light afterwards
#include "/lib/common.glsl"

uniform sampler2D gtexture;

in vec4 tint;
in vec4 place;

/* RENDERTARGETS: 0 */
layout(location = 0) out vec4 color;

void main() {
	color = texture(gtexture, place.xy) * tint;
}
