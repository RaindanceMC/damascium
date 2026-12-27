// What each piece of the atlas belongs to, one number each. See KindMap.java
uniform usampler2D Kinds;

uint kindAt(vec2 texel) {
	return textureLod(Kinds, texel, 0.0).r;
}
