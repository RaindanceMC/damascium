// What each piece of the atlas belongs to, a byte each. See KindMap.java. Asks for mood.glsl
uniform usamplerBuffer Kinds;

uint kindAt(vec2 texel) {
	ivec2 cell = ivec2(texel * vec2(KindsSize));
	int at = cell.y * KindsSize.x + cell.x;
	return texelFetch(Kinds, at >> 2).r >> 8 * (at & 3) & 0xFFu;
}
