// The pictures of light that rays make, for the programs deferred1*.csh. All have this part of the pixels along each side
//
// raysNow, raysNext  light, and from how many pictures it is
// raysOld            the same of the last picture
// rayPlaces          how far away it was then, and its normal
#if RAY_LIGHT == 1
const int RAY_PIXEL = 2;
#else
const int RAY_PIXEL = 1;
#endif

uint packPlace(float away, float normal) {
	return packHalf2x16(vec2(min(away, 60000.0), 0.0)) & 0xFFFFu | uint(normal * 65535.0 + 0.5) << 16;
}
