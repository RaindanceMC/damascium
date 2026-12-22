#version 120
uniform sampler2D colortex0;
uniform sampler2D colortex1;
uniform float tiny_pulse;
varying vec2 uv;
void main() {
	vec3 color = texture2D(colortex0, uv).rgb;
	// A corner shows the normals
	gl_FragColor = vec4(uv.x > 0.75 && uv.y > 0.75 ? texture2D(colortex1, (uv - 0.75) * 4.0).rgb : color, 1.0 + tiny_pulse * 0.0);
}
