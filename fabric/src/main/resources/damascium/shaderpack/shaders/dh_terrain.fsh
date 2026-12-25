#version 330 compatibility
#include "/lib/common.glsl"
#include "/lib/targets.glsl"

in vec4 tint;
in vec2 levels;
flat in vec2 surface;

/* RENDERTARGETS: 0,1 */
layout(location = 0) out vec4 color;
layout(location = 1) out vec4 data;

void main() {
	color = vec4(tint.rgb, 1.0);
	data = vec4(pack2(levels), surface, 1.0);
}
