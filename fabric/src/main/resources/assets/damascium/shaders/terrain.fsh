#if !defined(ALPHA_TEST) && !defined(HULLS) && !defined(OLD)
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

#ifdef OLD
// Until GLSL 4.20 both sides have to say it
invariant in float vertexDistance;
invariant in vec4 vertexColor;
invariant in vec2 texCoord0;
#else
in float vertexDistance;
in vec4 vertexColor;
in vec2 texCoord0;
#endif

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
