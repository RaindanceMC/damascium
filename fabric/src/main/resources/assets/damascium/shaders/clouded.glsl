// The shadows of the clouds, one value for each corner. They are wide enough for that. Asks for mood.glsl
uniform sampler2D CloudMap;

float cloudAbove(vec3 from) {
	vec2 at = from.xz + CloudSlope * (CloudAt.w - from.y);
	return from.y < CloudAt.w ? textureLod(CloudMap, CloudAt.xy + at * CloudAt.z, 0.0).r : 0.0;
}
