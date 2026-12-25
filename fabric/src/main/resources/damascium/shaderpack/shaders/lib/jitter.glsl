uniform int frameCounter;
uniform float viewWidth;
uniform float viewHeight;

// Eight places within a pixel. The picture before and this one together then have finer edges than either
const vec2 PLACES[8] = vec2[8](vec2(0.0, -0.333), vec2(-0.5, 0.333), vec2(0.5, -0.778), vec2(-0.75, -0.111), vec2(0.25, 0.556),
		vec2(-0.25, -0.556), vec2(0.75, 0.111), vec2(-0.875, 0.778));

vec2 jitter() {
#ifdef SMOOTHING
	return PLACES[frameCounter & 7] / vec2(viewWidth, viewHeight) * 0.8;
#else
	return vec2(0.0);
#endif
}
