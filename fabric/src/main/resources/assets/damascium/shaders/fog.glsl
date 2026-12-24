// The same fog as in Minecraft's own fog.glsl
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

vec3 fogged(vec3 color, float vertexDistance) {
	if (vertexDistance <= FogStart) {
		return color;
	}
	float fog = vertexDistance < FogEnd ? smoothstep(FogStart, FogEnd, vertexDistance) : 1.0;
	return mix(color, FogColor.rgb, fog * FogColor.a);
}
