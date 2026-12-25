// Looks for what a surface mirrors in the picture itself. What is not in there, the sky takes the place of
uniform sampler2D colortex6;
uniform sampler2D colortex8;
uniform mat4 gbufferProjection;

// How far away the pixel is that is seen there, as a positive number
float distanceAt(vec2 uv) {
	return texelFetch(colortex8, ivec2(uv * vec2(textureSize(colortex8, 0))), 0).r;
}

vec2 toScreen(vec3 view) {
	return vec2(gbufferProjection[0].x, gbufferProjection[1].y) * view.xy / -view.z * 0.5 + 0.5;
}

// From is where the ray starts, both in view space. Alpha says how sure it is.
// In the picture the ray is a line that ends where it would arrive infinitely far away. So it is searched in steps of equal length on the
// screen, after a part t of the line it is 1 / (1 - t) times as far away as in the beginning
vec4 mirrored(vec3 from, vec3 direction, float dither) {
#if REFLECTIONS < 2
	return vec4(0.0);
#else
#if REFLECTIONS == 2
	const float PIXELS = 26.0;
	const float MOST = 12.0;
#else
	const float PIXELS = 10.0;
	const float MOST = 32.0;
#endif
	if (direction.z > -0.01) {
		return vec4(0.0);
	}
	vec2 start = toScreen(from);
	vec2 way = toScreen(direction) - start;
	vec2 border = (step(vec2(0.0), way) - start) / way;
	float end = min(min(border.x, border.y), 0.998);
	float looks = clamp(ceil(length(way * end * vec2(viewWidth, viewHeight)) / PIXELS), 3.0, MOST);
	float part = end / looks;
	float last = 0.0;
	for (float at = part * (0.25 + 0.75 * dither); at < end; at += part) {
		vec2 uv = start + way * at;
		float there = distanceAt(uv);
		if (-from.z > there * (1.0 - at)) {
			// Somewhere in the last step it went behind something
			float low = last;
			float high = at;
			for (int j = 0; j < 4; j++) {
				float middle = 0.5 * (low + high);
				if (-from.z > distanceAt(start + way * middle) * (1.0 - middle)) {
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
				vec2 rest = min(uv, 1.0 - uv);
				return vec4(textureLod(colortex6, uv, 0.0).rgb, smoothstep(0.0, 0.06, min(rest.x, rest.y)));
			}
		}
		last = at;
	}
	return vec4(0.0);
#endif
}
