// The shadows of the clouds, one value for each corner. They are wide enough for that
uniform sampler2D CloudMap;
// Where the camera is on it, how much of it a block is, and how high the clouds are above the camera
uniform vec4 CloudAt;
// How far the light goes to the side for each block that it comes down
uniform vec2 CloudSlope;

float cloudAbove(vec3 from) {
	vec2 at = from.xz + CloudSlope * (CloudAt.w - from.y);
	return from.y < CloudAt.w ? textureLod(CloudMap, CloudAt.xy + at * CloudAt.z, 0.0).r : 0.0;
}
