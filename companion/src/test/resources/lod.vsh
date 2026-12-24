#version 330 core
uniform mat4 dhProjection;
uniform mat4 gbufferModelView;
uniform mat4 gbufferModelViewInverse;
uniform mat4 iris_ModelViewMatrix;
uniform mat3 iris_NormalMatrix;
in uvec4 irisExtra;
in uvec4 vPosition;
in vec4 iris_color;
vec4 _vert_color;
vec3 _vert_normal;
vec2 TAAJitter(vec2 coord, float w) {
return coord + 0.001f * w;
}
vec4 getVertexPosition() {
return vec4(vPosition.xyz, 1.0f);
}
flat out int mat;
out vec2 lmCoord;
flat out vec3 upVec, sunVec;
out vec3 normal;
out vec3 playerPos;
out vec4 glColor;
void main() {
_vert_color = iris_color;
vec4 position = gbufferModelViewInverse * iris_ModelViewMatrix * getVertexPosition();
gl_Position = dhProjection * gbufferModelView * position;
gl_Position.xy = TAAJitter(gl_Position.xy, gl_Position.w);
mat = int(irisExtra.x);
lmCoord = vec2(0.5f);
normal = normalize(iris_NormalMatrix * _vert_normal);
upVec = vec3(0.0f, 1.0f, 0.0f);
sunVec = upVec;
playerPos = position.xyz;
glColor = _vert_color;
}
