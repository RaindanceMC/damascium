#version 330 compatibility
// Cracks darken the color of the block, which gets its light afterwards

uniform sampler2D gtexture;
uniform float alphaTestRef;

in vec4 place;

/* RENDERTARGETS: 0 */
layout(location = 0) out vec4 color;

void main() {
	color = texture(gtexture, place.xy);
	if (color.a < alphaTestRef) {
		discard;
	}
}
