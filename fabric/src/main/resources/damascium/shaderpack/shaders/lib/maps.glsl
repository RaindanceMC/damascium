// What resource packs say about a surface in the format labPBR: a texture with its slopes, and one with how it shines and glows
uniform sampler2D normals;
uniform sampler2D specular;

flat in vec4 along;

#if defined TERRAIN && PARALLAX > 0
flat in vec4 sprite;
in vec3 fromEye;

// Follows the eye below the surface until it meets the ground, which is up to a quarter of a block deep. The texture goes on at its other side
vec2 below(vec2 uv, vec3 normal, vec3 aside, vec3 other, mat2 change) {
	float away = length(fromEye);
	float deep = 0.25 * PARALLAX / 100.0 * smoothstep(float(PARALLAX_DISTANCE), 0.6 * float(PARALLAX_DISTANCE), away);
	vec3 way = vec3(dot(fromEye, aside), dot(fromEye, other), dot(fromEye, normal));
	if (deep <= 0.0 || way.z > -0.02 * away || textureGrad(normals, uv, change[0], change[1]).a >= 0.999) {
		return uv;
	}
	const int PLACES = 32;
	vec2 step_ = way.xy / -way.z * deep / float(PLACES) * 2.0 * sprite.zw;
	vec2 first = sprite.xy - sprite.zw;
	vec2 at = uv;
	for (int i = 0; i < PLACES; i++) {
		if (textureGrad(normals, at, change[0], change[1]).a >= 1.0 - float(i) / float(PLACES)) {
			break;
		}
		at = first + mod(at + step_ - first, 2.0 * sprite.zw);
	}
	return at;
}
#endif

// Changes what the texture alone would say. Last comes how much is mirrored, and glow. 1 if the pack says nothing
void mapped(vec2 uv, vec3 normal, vec3 aside, vec3 other, mat2 change, inout float corners, out vec3 slope, out float smooth_, out float more) {
	vec4 shape = textureGrad(normals, uv, change[0], change[1]);
	vec2 tilt = shape.rg * 2.0 - 1.0;
	tilt = mix(tilt, vec2(0.0), lessThan(abs(tilt), vec2(0.012))) * MAP_STRENGTH / 100.0;
	slope = normalize(aside * tilt.x + other * tilt.y + normal * sqrt(max(1.0 - dot(tilt, tilt), 0.04)));
	corners *= mix(1.0, shape.b, CORNER_SHADE / 100.0);
	vec4 shine = textureGrad(specular, uv, change[0], change[1]);
	float glow = shine.a > 0.997 ? 0.0 : shine.a;
	bool isPlain = shine.r + shine.g + glow == 0.0;
	smooth_ = isPlain ? 0.0 : shine.r;
	more = isPlain ? 1.0 : pack2(vec2(shine.g, glow));
}
