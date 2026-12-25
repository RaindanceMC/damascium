#version 330 compatibility
// The outline of a block is a line that becomes a flat strip here
#include "/lib/common.glsl"
#include "/lib/jitter.glsl"
#include "/lib/materials.glsl"

out vec4 tint;
out vec4 place;
flat out vec2 surface;

void main() {
	vec2 size = vec2(viewWidth, viewHeight);
	vec4 view = gl_ModelViewMatrix * gl_Vertex;
	view.xyz *= 1.0 - 1.0 / 256.0;
	vec4 from = gl_ProjectionMatrix * view;
	vec4 to = gl_ProjectionMatrix * (view + gl_ModelViewMatrix * vec4(gl_Normal, 0.0));
	vec2 along = normalize((to.xy / to.w - from.xy / from.w) * size);
	vec2 aside = vec2(-along.y, along.x) * max(2.2, viewHeight / 540.0) / size;
	aside *= aside.x < 0.0 ? -1.0 : 1.0;
	gl_Position = from;
	gl_Position.xy += (gl_VertexID % 2 == 0 ? aside : -aside) * from.w + jitter() * from.w;
	tint = gl_Color;
	place = vec4(0.0);
	surface = vec2(packNormal(vec3(0.0, 1.0, 0.0)), pack2(vec2(float(UNLIT) / 255.0, 0.0)));
}
