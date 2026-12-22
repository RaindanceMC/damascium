#version 120
const int shadowMapResolution = 1024;
const float shadowDistance = 96.0;
uniform sampler2D colortex0;
uniform sampler2D depthtex0;
uniform sampler2D shadowtex1;
uniform mat4 gbufferProjectionInverse;
uniform mat4 gbufferModelViewInverse;
uniform mat4 shadowModelView;
uniform mat4 shadowProjection;
varying vec2 uv;
/* DRAWBUFFERS:0 */
void main() {
	vec3 color = texture2D(colortex0, uv).rgb;
	float depth = texture2D(depthtex0, uv).r;
	if (depth < 1.0) {
		vec4 view = gbufferProjectionInverse * vec4(vec3(uv, depth) * 2.0 - 1.0, 1.0);
		vec4 place = gbufferModelViewInverse * vec4(view.xyz / view.w, 1.0);
		vec3 map = (shadowProjection * shadowModelView * place).xyz * 0.5 + 0.5;
		if (map == clamp(map, 0.0, 1.0) && texture2D(shadowtex1, map.xy).r < map.z - 0.002) {
			color *= 0.5;
		}
	}
	gl_FragData[0] = vec4(color, 1.0);
}
