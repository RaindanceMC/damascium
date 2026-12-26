// By how much a shader pack shifts the whole picture, found out by corners that are nowhere in the world. See docs/PROOF.md, lemma 8
const float damascium_perUnit = 1.0 / 67108864.0;
const int damascium_mostUnits = 4096; // between two of these corners, about a tenth of a pixel

// Only if all of them found the same. They write the least x and y and the largest ones
bool damascium_isShift(ivec4 found) {
	return all(lessThanEqual(found.xy, found.zw)) && all(lessThanEqual(found.zw - found.xy, ivec2(damascium_mostUnits)));
}

// On the screen, which is 2 units wide
vec2 damascium_shift(ivec4 found) {
	return damascium_isShift(found) ? 0.5 * (vec2(found.xy) + vec2(found.zw)) * damascium_perUnit : vec2(0.0);
}
