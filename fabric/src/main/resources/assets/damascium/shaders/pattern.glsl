// What the color of a face, its mean, does not know: how the texture that lies on each of its blocks goes, and how dark the blocks around it
// make its edges. For fragment shaders that know where on the face they are and what farpack.glsl calls its pattern: its size along both
// axes, and then its texture, what stands around it and its side. Needs edges.glsl

// As in FarTextures: where it is in the atlas, what makes it 1 on average, and what a shader pack knows about its block
struct FarTexture { vec4 area; vec4 perMean; vec4 block; };
layout(std430, binding = 13) readonly buffer DamasciumTextures { FarTexture farTextures[]; };

// Which way the texture of a side goes along both axes, as it does on whole blocks
vec2 farWay(uint side) {
	return vec2(side == 2u || side == 5u ? -1.0 : 1.0, side == 1u ? 1.0 : -1.0);
}

vec2 farOnAtlas(vec2 onFace, uvec2 pattern, vec4 area) {
	return area.xy + min(fract(onFace * farWay(pattern.y >> 24)), 0.9999) * area.zw;
}

// Right and up is by how much the place differs in the next pixels. Holes have the mean as well, and so has a face without a texture
vec3 farPattern(sampler2D atlas, vec2 onFace, vec2 right, vec2 up, uvec2 pattern) {
	uint number = pattern.y & 0xFFFFu;
	if (number == 0u) {
		return vec3(1.0);
	}
	FarTexture found = farTextures[number];
	vec4 texel = textureGrad(atlas, farOnAtlas(onFace, pattern, found.area), right * found.area.zw, up * found.area.zw) * found.perMean;
	return mix(vec3(1.0), texel.rgb, min(texel.a, 1.0));
}

// What the color of a face was before its texture came into it
vec3 farTint(vec3 color, uint number) {
	return number == 0u ? color : min(color * farTextures[number].perMean.rgb, 1.0);
}

// The same for plants. Their pixels have the size that they have nearby, because the edges of a blade depend on it
vec4 farBlade(sampler2D atlas, vec2 onFace, uvec2 pattern) {
	FarTexture found = farTextures[pattern.y & 0xFFFFu];
	vec4 texel = textureLod(atlas, farOnAtlas(onFace, pattern, found.area), 0.0);
	return vec4(texel.rgb * found.perMean.rgb, texel.a);
}

vec2 farSizeOf(uvec2 pattern) {
	return vec2(pattern.x & 0xFFFFu, pattern.x >> 16);
}

// What the edges leave of the light, where a pixel is so many blocks wide
float farShade(vec2 onFace, vec2 pixel, uvec2 pattern) {
	uint edges = pattern.y >> 16 & 0xFFu;
	return edges == 0u ? 1.0 : 1.0 - farDarkness(edges, onFace, pixel, farSizeOf(pattern));
}
