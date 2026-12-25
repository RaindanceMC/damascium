// What a surface mirrors, found by rays through the blocks. Unlike lib/mirror.glsl it also knows what the screen does not show
#ifdef IS_DAMASCIUM
// Which look a block has, and for each side of a look: place in the atlas, width, color. See VoxelLooks of the mod
uniform usampler3D looksAround;
uniform usampler2D looks;
uniform sampler2D atlas;

// The texture where the ray has hit it. Alpha is 0 in holes
vec4 textureOf(Hit hit, vec3 inside) {
	uint number = texelFetch(looksAround, slotOf(hit.block), 0).r;
	if (number == 0u) {
		return vec4(paintOf(hit.paint), 1.0);
	}
	int perRow = textureSize(looks, 0).x / 6;
	uvec4 look = texelFetch(looks, ivec2(int(number) % perRow * 6 + hit.side, int(number) / perRow), 0);
	vec2 at = hit.side == 0 ? vec2(inside.x, 1.0 - inside.z) : hit.side == 1 ? inside.xz : hit.side == 2 ? vec2(1.0 - inside.x, 1.0 - inside.y)
		: hit.side == 3 ? vec2(inside.x, 1.0 - inside.y) : hit.side == 4 ? vec2(inside.z, 1.0 - inside.y) : vec2(1.0 - inside.z, 1.0 - inside.y);
	float wide = float(look.z & 0x7FFFu);
	vec4 color = texelFetch(atlas, ivec2(look.xy) + ivec2(clamp(at, 0.0, 0.999) * wide), 0);
	color.rgb = toLight(color.rgb);
	if ((look.z & 0x8000u) != 0u) {
		vec3 mean = toLight(vec3(look.w >> 11, look.w >> 5 & 63u, look.w & 31u) / vec3(31.0, 63.0, 31.0));
		color.rgb *= min(paintOf(hit.paint) / max(mean, 0.002), 4.0);
	}
	return color;
}
#else
vec4 textureOf(Hit hit, vec3 inside) {
	return vec4(paintOf(hit.paint), 1.0);
}
#endif

// Alpha is 0 where the ray left the volume, the sky knows better what is there
vec4 worldMirrored(vec3 scene, vec3 normal, vec3 direction) {
	vec3 from = toVolume(scene + normal * (0.01 + 0.002 * length(scene)));
	vec3 through = vec3(1.0);
	// Leaves have holes
	for (int i = 0; i < 4; i++) {
		Hit hit;
		if (!follow(from, direction, 400.0, THROUGH_GLASS, hit)) {
			return vec4(0.0);
		}
		through *= hit.through;
		if (hit.kind == WATER_VOXEL) {
			return vec4(vec3(0.028, 0.076, 0.094) * skyLight() * 1.5 * through, 0.8);
		}
		vec3 place = from + direction * hit.way;
		vec4 color = textureOf(hit, clamp(place - vec3(hit.block), 0.0, 1.0));
		if (color.a > 0.1 || i == 3) {
			vec3 arrives = faceLight(hit) / max(paintOf(hit.paint), 0.01);
			vec3 light = color.rgb * arrives;
			int material = hit.kind < NAMED_VOXEL || hit.kind >= LIGHT_VOXEL ? 0 : int((hit.kind & NAME_BITS) % 100u);
			if (material == GLOWING || material == LAVA) {
				light += color.rgb * 2.4 * (0.35 + luminance(color.rgb));
			}
			return vec4(light * through, 1.0);
		}
		from = place + direction * 1.001;
	}
	return vec4(0.0);
}
