// Writes down what is there, see lib/solid.vsh
// WITHOUT_HOLES  the texture covers all of it
#include "/lib/common.glsl"
#include "/lib/targets.glsl"

uniform sampler2D gtexture;
uniform float alphaTestRef;
#ifdef COLORED
uniform vec4 entityColor;
#endif

in vec4 tint;
in vec4 place;
flat in vec2 surface;

/* RENDERTARGETS: 0,1 */
layout(location = 0) out vec4 color;
layout(location = 1) out vec4 data;

void main() {
#ifdef WITHOUT_TEXTURE
	color = tint;
#else
	color = texture(gtexture, place.xy);
#ifndef WITHOUT_HOLES
	if (color.a < alphaTestRef) {
		discard;
	}
#endif
	color.rgb *= tint.rgb;
#endif
#ifdef COLORED
	color.rgb = mix(color.rgb, entityColor.rgb, entityColor.a);
#endif
#ifdef TERRAIN
	color.a = tint.a;
#elif !defined BLENDS
	color.a = 1.0;
#else
	color.a *= tint.a;
#endif
	data = vec4(pack2(place.zw), surface, 1.0);
}
