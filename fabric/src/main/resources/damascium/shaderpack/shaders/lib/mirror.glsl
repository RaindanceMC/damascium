// Looks for what a surface mirrors in the picture itself. What is not in there, the sky takes the place of
uniform sampler2D colortex6;
uniform sampler2D colortex8;
uniform mat4 gbufferProjection;

#if REFLECTIONS == 3
const float PIXELS = 10.0;
const float MOST = 32.0;
#else
const float PIXELS = 26.0;
const float MOST = 12.0;
#endif

// How far away the pixel is that is seen there, as a positive number
float distanceAt(vec2 uv) {
	return texelFetch(colortex8, ivec2(uv * vec2(textureSize(colortex8, 0))), 0).r;
}

vec2 toScreen(vec3 view) {
	return vec2(gbufferProjection[0].x, gbufferProjection[1].y) * view.xy / -view.z * 0.5 + 0.5;
}

// From is where the ray starts, both in view space. Finds where on the screen it arrives, how far away that is, and how sure it is.
// In the picture the ray is a line that ends where it would arrive infinitely far away. So it is searched in steps of equal length on the
// screen, after a part t of the line it is 1 / (1 - t) times as far away as in the beginning
float mirrorSearch(vec3 from, vec3 direction, float dither, out vec2 uv, out float there) {
	uv = vec2(0.0);
	there = 0.0;
	if (direction.z > -0.01) {
		return 0.0;
	}
	vec2 start = toScreen(from);
	vec2 way = toScreen(direction) - start;
	// A ray that leaves at the side, but not far, is bent back in. What stands there looks much like its neighbor, the sky does not
	float beyond = max(abs(start.x + way.x - 0.5) - 0.485, 0.0);
	way.x -= sign(way.x) * min(beyond, 0.15);
	vec2 border = (step(vec2(0.0), way) - start) / way;
	float end = min(min(border.x, border.y), 0.998);
	float looks = clamp(4.0 * ceil(length(way * end * vec2(viewWidth, viewHeight)) / (4.0 * PIXELS)), 4.0, MOST);
	float part = end / looks;
	vec2 size = vec2(textureSize(colortex8, 0));
	vec2 first = start * size;
	vec2 along = way * size;
	// Four steps at once, because the graphics card can wait for all of them together
	for (float at = part * (0.25 + 0.75 * dither); at < end; at += 4.0 * part) {
		vec4 places = at + part * vec4(0.0, 1.0, 2.0, 3.0);
		vec4 distances = vec4(texelFetch(colortex8, ivec2(first + along * places.x), 0).r, texelFetch(colortex8, ivec2(first + along * places.y), 0).r,
				texelFetch(colortex8, ivec2(first + along * places.z), 0).r, texelFetch(colortex8, ivec2(first + along * places.w), 0).r);
		vec4 isBehind = step(distances * (1.0 - places), vec4(-from.z)) * step(places, vec4(end));
		if (dot(isBehind, isBehind) == 0.0) {
			continue;
		}
		for (int i = 0; i < 4; i++) {
			if (isBehind[i] == 0.0) {
				continue;
			}
			// Somewhere in the last step it went behind something
			float low = max(places[i] - part, 0.0);
			float high = places[i];
			for (int j = 0; j < 4; j++) {
				float middle = 0.5 * (low + high);
				if (-from.z > texelFetch(colortex8, ivec2(first + along * middle), 0).r * (1.0 - middle)) {
					high = middle;
				} else {
					low = middle;
				}
			}
			uv = start + way * high;
			there = distanceAt(uv);
			float reached = -from.z / (1.0 - high);
			// Unless it only passes behind something that stands closer
			if (reached - there < 0.5 + 0.15 * reached) {
				vec2 rest = smoothstep(vec2(0.0), vec2(0.015, 0.06), min(uv, 1.0 - uv));
				return rest.x * rest.y;
			}
		}
	}
	return 0.0;
}
