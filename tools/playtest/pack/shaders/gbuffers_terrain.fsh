#version 120
uniform sampler2D texture;
varying vec2 uv;
varying vec2 light;
varying float same;
/* DRAWBUFFERS:01 */
void main() {
	vec4 color = texture2D(texture, uv);
	if (color.a < 0.1) {
		discard;
	}
	gl_FragData[0] = vec4(1.0, 0.0, 1.0, 1.0) * same;
	gl_FragData[1] = vec4(light, 0.0, 1.0);
}
