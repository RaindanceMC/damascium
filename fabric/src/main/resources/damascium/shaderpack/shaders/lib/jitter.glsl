uniform int frameCounter;
uniform float viewWidth;
uniform float viewHeight;
// How many of the window's pixels this picture has along each side. Only Damascium knows it, others leave a zero
uniform float resolutionScale;

// Eight places within a pixel. The picture before and this one together then have finer edges than either
const vec2 PLACES[8] = vec2[8](vec2(0.0, -0.333), vec2(-0.5, 0.333), vec2(0.5, -0.778), vec2(-0.75, -0.111), vec2(0.25, 0.556),
		vec2(-0.25, -0.556), vec2(0.75, 0.111), vec2(-0.875, 0.778));

bool isEnlarged() { return resolutionScale > 0.0 && resolutionScale < 0.999; }

vec2 jitter() {
#ifdef SMOOTHING
	if (isEnlarged()) {
		// Several pixels of the window lie within this one, and each of them wants to be hit. These places never leave a gap for long
		return (fract(0.5 + float(frameCounter & 31) * vec2(0.7548776662, 0.5698402910)) * 2.0 - 1.0) / vec2(viewWidth, viewHeight);
	}
	return PLACES[frameCounter & 7] / vec2(viewWidth, viewHeight) * 0.8;
#else
	return vec2(0.0);
#endif
}
