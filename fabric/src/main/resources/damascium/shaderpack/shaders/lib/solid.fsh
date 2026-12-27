// Writes down what is there, see lib/solid.vsh
// WITHOUT_HOLES  the texture covers all of it
// MAPPED  resource packs may say more about it, see lib/maps.glsl
// ROUNDED  the normal is blended between the corners
// KEEPS_LIGHT  what lies behind stays in its light and only gets another color. Leaves a 0 where it was, for the sky
// SCATTERED  see-through, but it has to be there before anything gets its light. So only some of its pixels are drawn, others each time
#include "/lib/common.glsl"
#include "/lib/targets.glsl"
#if RESOURCE_MAPS == 0
#undef MAPPED
#endif

uniform sampler2D gtexture;
uniform float alphaTestRef;
#ifdef COLORED
uniform vec4 entityColor;
#endif

#ifdef SCATTERED
uniform int frameCounter;
#endif

in vec4 tint;
in vec4 place;
flat in vec2 surface;
#ifdef ROUNDED
in vec3 rounded;
#endif
#ifdef MAPPED
#include "/lib/maps.glsl"
#endif

/* RENDERTARGETS: 0,1 */
layout(location = 0) out vec4 color;
layout(location = 1) out vec4 data;

void main() {
#ifdef WITHOUT_TEXTURE
	color = tint;
#else
	vec2 uv = place.xy;
#ifdef MAPPED
	mat2 change = mat2(dFdx(uv), dFdy(uv));
#ifdef ROUNDED
	vec3 normal = normalize(rounded);
#else
	vec3 normal = unpackNormal(surface.x);
#endif
	vec3 other = cross(along.xyz, normal) * along.w;
#if defined TERRAIN && PARALLAX > 0
	uv = below(uv, normal, along.xyz, other, change);
#endif
	color = textureGrad(gtexture, uv, change[0], change[1]);
#else
	color = texture(gtexture, uv);
#endif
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
#ifdef SCATTERED
	if (ditherAt(gl_FragCoord.xy + 61.0 * fract(gl_FragCoord.z * 971.0) + 5.588238 * float(frameCounter % 64)) > color.a) {
		discard;
	}
#endif
#ifdef TERRAIN
	color.a = tint.a;
#elif !defined BLENDS
	color.a = 1.0;
#else
	color.a *= tint.a;
#endif
#ifdef KEEPS_LIGHT
	data = vec4(0.0);
#else
	data = vec4(pack2(place.zw), surface, 1.0);
#ifdef ROUNDED
	data.y = packNormal(normalize(rounded));
#endif
#endif
#ifdef MAPPED
	vec3 slope;
	float smooth_;
	mapped(uv, normal, along.xyz, other, change, color.a, slope, smooth_, data.w);
	int material = int(unpack2(surface.y).x * 255.0 + 0.5);
	// Plants get their light as if they lay flat, or their two halves would differ
	if (material == 0 || material > 4) {
		data.y = packNormal(slope);
	}
	data.z = pack2(vec2(float(material) / 255.0, smooth_));
#endif
}
