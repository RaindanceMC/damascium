#version 120
const int shadowMapResolution = 512;
const float shadowDistance = 64.0;
uniform sampler2D colortex0;
uniform sampler2D colortex1;
uniform sampler2D shadowtex0;
varying vec2 uv;
/* DRAWBUFFERS:0 */
void main() {
	// Asks for the shadow map and leaves the picture as it is
	float depth = texture2D(shadowtex0, uv).x + texture2D(colortex1, uv).x;
	gl_FragData[0] = texture2D(colortex0, uv) * min(1.0, 1.0 + depth);
}
