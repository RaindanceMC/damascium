#version 330 core
uniform mat4 dhProjectionInverse;
uniform mat4 gbufferModelViewInverse;
uniform mat3 iris_NormalMatrix;
uniform float far;
uniform float viewWidth;
uniform float viewHeight;
layout(location = 0) out vec4 iris_FragData0;
flat in int mat;
in vec2 lmCoord;
flat in vec3 upVec, sunVec;
in vec3 normal;
in vec3 playerPos;
in vec4 glColor;
float NdotU = dot(normal, upVec);
void main() {
vec4 color = vec4(glColor.rgb, 1.0f);
vec3 screenPos = vec3(gl_FragCoord.xy / vec2(viewWidth, viewHeight), gl_FragCoord.z);
float lengthCylinder = max(length(playerPos.xz), abs(playerPos.y));
color.a *= smoothstep(far * 0.4f, far * 0.6f, lengthCylinder);
if (color.a < 0.5f) discard;
color.rgb *= NdotU * lmCoord.y * screenPos.z;
iris_FragData0 = color;
}
