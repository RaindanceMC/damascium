#version 330 compatibility
// By day there is nothing to draw. A night without northern lights has to wipe away those of the last one
#include "/lib/common.glsl"
#include "/lib/night.glsl"

uniform mat4 gbufferModelViewInverse;
uniform vec3 sunPosition;
uniform bool hasSkylight;
uniform bool hasCeiling;

out vec2 uv;

void main() {
	vec3 sun = normalize(mat3(gbufferModelViewInverse) * sunPosition);
	bool isNight = hasSkylight ? nightIs(sun) > 0.0 : !hasCeiling;
	gl_Position = isNight ? ftransform() : vec4(2.0, 2.0, 2.0, 1.0);
	uv = gl_MultiTexCoord0.xy;
}
