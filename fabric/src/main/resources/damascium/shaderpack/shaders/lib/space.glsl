// From the depth of a pixel to a place in the world, from the camera on. Far terrain has a depth of its own, because the one of the game ends
// not far behind the chunks
uniform mat4 gbufferProjectionInverse;
uniform mat4 gbufferModelViewInverse;
uniform sampler2D depthtex0;
#ifdef DISTANT_HORIZONS
uniform mat4 dhProjectionInverse;
#ifdef BEHIND_WATER
uniform sampler2D dhDepthTex1;
#define FAR_DEPTH dhDepthTex1
#else
uniform sampler2D dhDepthTex0;
#define FAR_DEPTH dhDepthTex0
#endif
#endif

// BEHIND_WATER  far terrain without its water
const int NEAR = 0;
const int FAR = 1;
const int NOTHING = 2;

vec3 toView(vec2 uv, float depth, mat4 projectionInverse) {
	vec4 view = projectionInverse * vec4(vec3(uv, depth) * 2.0 - 1.0, 1.0);
	return view.xyz / view.w;
}

vec3 toScene(vec3 view) {
	return mat3(gbufferModelViewInverse) * view + gbufferModelViewInverse[3].xyz;
}

// What a pixel shows, and where in view space. The direction is right even if there is nothing
int seenAt(vec2 uv, sampler2D near, float handScale, out vec3 view) {
	ivec2 at = ivec2(uv * vec2(textureSize(near, 0)));
	float depth = texelFetch(near, at, 0).r;
	if (depth < 1.0) {
		view = toView(uv, handScale == 1.0 ? depth : (depth - 0.5) * handScale + 0.5, gbufferProjectionInverse);
		return NEAR;
	}
#ifdef DISTANT_HORIZONS
	float far = texelFetch(FAR_DEPTH, at, 0).r;
	if (far < 1.0) {
		view = toView(uv, far, dhProjectionInverse);
		return FAR;
	}
#endif
	view = toView(uv, 1.0, gbufferProjectionInverse);
	return NOTHING;
}
