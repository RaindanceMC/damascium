#version 330 compatibility
// The outline of a block is a line that becomes a flat strip here
#include "/lib/common.glsl"
#include "/lib/jitter.glsl"
#include "/lib/materials.glsl"

uniform float frameTimeCounter;

out vec4 tint;
out vec4 place;
flat out vec2 surface;

// Only the outline of a block is black and see-through
vec4 outlineColor(vec4 color) {
#if SELECTION == 1
	return vec4(1.0);
#elif SELECTION == 2
	return vec4(saturate(abs(fract(frameTimeCounter * 0.15 + vec3(0.0, 0.667, 0.333)) * 6.0 - 3.0) - 1.0), 1.0);
#elif SELECTION == 3
	return vec4(vec3(SELECTION_RED, SELECTION_GREEN, SELECTION_BLUE) / 255.0, 1.0);
#else
	return color;
#endif
}

void main() {
	bool isOutline = gl_Color.r + gl_Color.g + gl_Color.b == 0.0 && gl_Color.a < 0.9;
	float width = isOutline ? SELECTION_WIDTH / 100.0 : 1.0;
	vec2 size = vec2(viewWidth, viewHeight);
	vec4 view = gl_ModelViewMatrix * gl_Vertex;
	view.xyz *= 1.0 - 1.0 / 256.0;
	vec4 from = gl_ProjectionMatrix * view;
	vec4 to = gl_ProjectionMatrix * (view + gl_ModelViewMatrix * vec4(gl_Normal, 0.0));
	vec2 along = normalize((to.xy / to.w - from.xy / from.w) * size);
	vec2 aside = vec2(-along.y, along.x) * max(2.2, viewHeight / 540.0) * width / size;
	aside *= aside.x < 0.0 ? -1.0 : 1.0;
	gl_Position = from;
	gl_Position.xy += (gl_VertexID % 2 == 0 ? aside : -aside) * from.w + jitter() * from.w;
	tint = isOutline ? outlineColor(gl_Color) : gl_Color;
	place = vec4(0.0);
	surface = vec2(packNormal(vec3(0.0, 1.0, 0.0)), pack2(vec2(float(UNLIT) / 255.0, 0.0)));
}
