#version 120
varying vec2 uv;
varying vec2 light;
varying vec4 tint;
varying vec3 normal;
void main() {
	gl_Position = ftransform();
	uv = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
	light = (gl_TextureMatrix[1] * gl_MultiTexCoord1).xy;
	tint = gl_Color;
	normal = gl_NormalMatrix * gl_Normal;
}
