#version 120
const bool colortex2MipmapEnabled = true;
uniform sampler2D colortex2;
varying vec2 uv;
/* DRAWBUFFERS:0 */
void main() {
	// Only right if the last pass was seen, and half of it is blurred
	gl_FragData[0] = vec4((uv.x < 0.5 ? texture2D(colortex2, uv).rgb : texture2DLod(colortex2, uv, 3.0).rgb) * 0.5, 1.0);
}
