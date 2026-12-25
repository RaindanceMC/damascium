// Bright parts of a texture stand out from dark ones. Compares the paint next to this place, along the two sides of its block, with the paint here
vec3 inRelief(vec3 normal, vec3 scene, float away, float packed_, float here, vec2 size) {
	const float END = float(RELIEF_DISTANCE);
	if (away > END) {
		return normal;
	}
	vec3 side = abs(normal.y) > 0.5 ? vec3(1.0, 0.0, 0.0) : normalize(vec3(normal.z, 0.0, -normal.x));
	vec3 other = cross(normal, side);
	vec3 view = (gbufferModelView * vec4(scene, 1.0)).xyz;
	vec2 start = toScreen(view);
	vec2 slope = vec2(0.0);
	for (int i = 0; i < 2; i++) {
		vec3 step_ = mat3(gbufferModelView) * (i == 0 ? side : other) * 0.028;
		ivec2 at = ivec2(gl_FragCoord.xy + (toScreen(view + step_) - start) * size);
		// What belongs to another side has nothing to say
		if (texelFetch(colortex1, at, 0).y == packed_) {
			slope[i] = luminance(texelFetch(colortex0, at, 0).rgb) - here;
		}
	}
	slope = clamp(slope * 2.2, -0.7, 0.7) * RELIEF / 100.0 * smoothstep(END, 0.4 * END, away);
	return normalize(normal - side * slope.x - other * slope.y);
}
