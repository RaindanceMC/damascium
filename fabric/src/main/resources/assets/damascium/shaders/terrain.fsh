#if !defined(ALPHA_TEST) && !defined(HULLS)
layout(early_fragment_tests) in;
#endif

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;
#ifdef HULLS
uniform sampler2D HullBegin;
uniform sampler2D HullEnd;
#endif

in float vertexDistance;
in vec4 vertexColor;
in vec2 texCoord0;

out vec4 fragColor;

void main() {
#ifdef HULLS
	ivec2 pixel = ivec2(gl_FragCoord.xy);
	if (gl_FragCoord.z > texelFetch(HullBegin, pixel, 0).r && gl_FragCoord.z < texelFetch(HullEnd, pixel, 0).r) {
		discard;
	}
#endif
	vec4 color = texture(Sampler0, texCoord0) * vertexColor * ColorModulator;
#ifdef ALPHA_TEST
	if (color.a < ALPHA_TEST) {
		discard;
	}
#endif
	if (vertexDistance > FogStart) {
		float fog = vertexDistance < FogEnd ? smoothstep(FogStart, FogEnd, vertexDistance) : 1.0;
		color.rgb = mix(color.rgb, FogColor.rgb, fog * FogColor.a);
	}
	fragColor = color;
}
