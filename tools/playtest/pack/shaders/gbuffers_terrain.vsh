#version 120
attribute vec4 mc_Entity;
attribute vec4 mc_midTexCoord;
attribute vec4 at_tangent;
varying vec2 uv;
varying vec2 light;
varying float same;
void main() {
	gl_Position = ftransform();
	uv = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
	light = (gl_TextureMatrix[1] * gl_MultiTexCoord1).xy;
	// Always 1, but the compiler cannot know
	same = min(1.0, 1.0 + dot(at_tangent.xyz, at_tangent.xyz) + abs(mc_Entity.x) + mc_midTexCoord.x + dot(gl_Normal, gl_Normal));
}
