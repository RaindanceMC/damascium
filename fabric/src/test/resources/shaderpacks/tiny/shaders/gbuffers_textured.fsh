#version 120
uniform sampler2D texture;
uniform sampler2D lightmap;
varying vec2 uv;
varying vec2 light;
varying vec4 tint;
varying vec3 normal;
/* DRAWBUFFERS:01 */
void main() {
	gl_FragData[0] = texture2D(texture, uv) * tint * vec4(texture2D(lightmap, light).rgb, 1.0);
	gl_FragData[1] = vec4(normalize(normal) * 0.5 + 0.5, 1.0);
}
