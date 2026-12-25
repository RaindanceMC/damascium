uniform int frameCounter;
uniform float viewWidth;
uniform float viewHeight;
// How many of the window's pixels this picture has along each side. Only Damascium knows it, others leave a zero
uniform float resolutionScale;

// How far this picture lies beside where it belongs, see shaders.properties
uniform float shiftX;
uniform float shiftY;

bool isEnlarged() { return resolutionScale > 0.0 && resolutionScale < 0.999; }

vec2 jitter() {
#ifdef SMOOTHING
	return vec2(shiftX, shiftY);
#else
	return vec2(0.0);
#endif
}
