#version 120
/*
const int colortex2Format = RGBA16F;
const bool colortex3Clear = false;
*/
uniform sampler2D colortex0;
uniform sampler2D colortex1;
varying vec2 uv;
/* DRAWBUFFERS:23 */
void main() {
	gl_FragData[0] = vec4(texture2D(colortex0, uv).rgb * 2.0, 1.0);
	gl_FragData[1] = texture2D(colortex1, uv);
}
