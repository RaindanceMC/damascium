// Terrain nearby ends at another distance for every pixel, so no line shows where far terrain sets in. See docs/proof/horizon.md, 6
// CLEAR   takes back what no terrain has covered
// BEHIND  something else was there before, and this knows its depth. 0 if there was nothing
#ifdef CLEAR
uniform sampler2D Untouched;
#ifdef BEHIND
uniform sampler2D Behind;
#endif

void main() {
	if (texelFetch(Untouched, ivec2(gl_FragCoord.xy), 0).r == 0.0) {
		discard;
	}
	gl_FragDepth = 1.0;
#ifdef BEHIND
	float before = texelFetch(Behind, ivec2(gl_FragCoord.xy), 0).r;
	gl_FragDepth = before == 0.0 ? 1.0 : before;
#endif
}
#else
uniform mat4 ToScreen; // from the camera
uniform mat4 FromScreen;
uniform vec2 ScreenSize;
uniform vec2 Range; // where the first and where the last pixels end, in blocks
uniform float Sea; // how high above the camera its surface lies
uniform float Turn; // moves the pattern

out float untouched;

vec3 placeOf(vec2 screen, float depth) {
	vec4 place = FromScreen * vec4(screen, depth, 1.0);
	return place.xyz / place.w;
}

// From 0 to 1, as different as possible between neighbors: the interleaved gradient noise of Jorge Jimenez
float shareOf(vec2 pixel) {
	return fract(52.9829189 * fract(dot(pixel, vec2(0.06711056, 0.00583715))));
}

void main() {
	vec2 screen = gl_FragCoord.xy / ScreenSize * 2.0 - 1.0;
	vec3 from = placeOf(screen, -1.0);
	vec3 way = placeOf(screen, 1.0) - from;
	float end = mix(Range.x, Range.y, shareOf(gl_FragCoord.xy + Turn));
	// The line of sight leaves the cylinder of that radius around the camera
	float a = dot(way.xz, way.xz);
	float b = dot(from.xz, way.xz);
	float c = dot(from.xz, from.xz) - end * end;
	float part = (sqrt(b * b - a * c) - b) / a;
	vec4 wall = ToScreen * vec4(from + part * way, 1.0);
	// The ground below water belongs to that water, even if it lies further away
	bool isBelowSea = from.y > Sea && from.y + part * way.y < Sea;
	gl_FragDepth = part < 1.0 && !isBelowSea ? wall.z / wall.w * 0.5 + 0.5 : 1.0;
	untouched = 1.0;
}
#endif
