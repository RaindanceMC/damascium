// Where terrain nearby ends in each pixel, if far terrain is there as well. See docs/proof/horizon.md, 6

// From 0 to 1, as different as possible between neighbors: the interleaved gradient noise of Jorge Jimenez
float ringShare(vec2 pixel) {
	return fract(52.9829189 * fract(dot(pixel, vec2(0.06711056, 0.00583715))));
}

// How many blocks away along the ground
// range  where the first and where the last pixels end
// turn   moves the pattern
float ringEnd(vec2 pixel, vec2 range, float turn) {
	return mix(range.x, range.y, ringShare(pixel + turn));
}
