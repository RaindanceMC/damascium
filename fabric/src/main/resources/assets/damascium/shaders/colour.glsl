// Unpacks four bytes into a color between 0 and 1
vec4 colour(uint bytes) {
#ifdef OLD
	return vec4(bytes & 0xFFu, (bytes >> 8) & 0xFFu, (bytes >> 16) & 0xFFu, bytes >> 24) / 255.0;
#else
	return unpackUnorm4x8(bytes);
#endif
}
