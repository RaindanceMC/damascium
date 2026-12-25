// What happens inside of a camera, or an eye. All of it reads the finished picture in colortex3

// How far the picture has moved here since the last one, on the screen
vec2 movedBy(vec2 at, vec3 view) {
	vec4 before = gbufferPreviousProjection * (gbufferPreviousModelView * vec4(toScene(view) + cameraPosition - previousCameraPosition, 1.0));
	return at - (before.xy / before.w * 0.5 + 0.5);
}

vec3 blurredByMotion(vec2 at, vec3 view, float dither) {
	vec2 way = movedBy(at, view) * 0.5 * MOTION_BLUR / 100.0;
	float far_ = length(way);
	way *= min(1.0, 0.045 / max(far_, 1e-5));
	vec3 sum = vec3(0.0);
	for (int i = 0; i < 8; i++) {
		sum += textureLod(colortex3, clamp(at + way * ((float(i) + dither) / 8.0 - 0.5), 0.001, 0.999), 0.0).rgb;
	}
	return sum / 8.0;
}

// How large a point gets when it is not in focus, as a part of the height of the screen
float blurAt(float away, float focus) {
	float blur = 0.030 * DEPTH_OF_FIELD / 100.0 * abs(1.0 / focus - 1.0 / away) * min(focus, 6.0);
	return min(blur + 0.0045 * FAR_BLUR / 100.0 * smoothstep(60.0, 420.0, away), 0.022);
}

float awayAt(vec2 at) {
	vec3 view;
	return seenAt(at, depthtex0, 1.0, view) == NOTHING ? 1e4 : -view.z;
}

vec3 blurredByLens(vec2 at, float away, float focus, float dither) {
	float size = blurAt(away, focus);
	const int LOOKS = 24;
	vec3 sum = textureLod(colortex3, at, 0.0).rgb;
	float weights = 1.0;
	float shape = viewHeight / viewWidth;
	for (int i = 0; i < LOOKS; i++) {
		float angle = float(i) * 2.39996 + dither * 2.0 * PI;
		vec2 off = vec2(cos(angle) * shape, sin(angle)) * sqrt((float(i) + 0.5) / float(LOOKS)) * 0.022;
		vec2 there = clamp(at + off, 0.001, 0.999);
		float other = awayAt(there);
		// Another point reaches this one if it is blurred far enough itself. One behind it counts only as far as this one is blurred
		float reach = blurAt(other, focus);
		reach = other > away ? min(reach, size) : reach;
		float weight = smoothstep(0.0, 0.0015, reach - length(off * vec2(1.0 / shape, 1.0)) + 0.0008);
		vec3 light = textureLod(colortex3, there, 0.0).rgb;
		sum += light * weight;
		weights += weight;
	}
	return sum / weights;
}

// Spots on a line through the middle of the screen, and a glow around the sun that is a bit too large
vec3 flare(vec2 at) {
	vec4 place = gbufferProjection * vec4(sunPosition, 1.0);
	if (place.w <= 0.0) {
		return vec3(0.0);
	}
	vec2 sun = place.xy / place.w * 0.5 + 0.5;
	vec2 inside = smoothstep(vec2(-0.08), vec2(0.06), min(sun, 1.0 - sun));
	float seen = 0.0;
	for (int i = 0; i < 12; i++) {
		float angle = float(i) * 2.39996;
		vec2 there = sun + vec2(cos(angle), sin(angle)) * sqrt(float(i) / 12.0) * 0.016;
		seen += texture(depthtex0, there).r >= 1.0 ? min(luminance(textureLod(colortex3, there, 0.0).rgb) * 0.12, 1.0) : 0.0;
	}
	seen *= inside.x * inside.y / 12.0 * (1.0 - rainStrength);
	if (seen <= 0.0) {
		return vec3(0.0);
	}
	vec2 wide = vec2(viewWidth / viewHeight, 1.0);
	vec2 line = 0.5 - sun;
	vec3 sum = vec3(0.0);
	for (int i = 0; i < 7; i++) {
		float along = 0.45 + 0.31 * float(i) + 0.13 * sin(float(i) * 5.0);
		float size = 0.018 + 0.030 * abs(sin(float(i) * 2.3 + 0.7));
		float off = length((at - sun - line * along) * wide) / size;
		vec3 color = 0.5 + 0.5 * cos(float(i) * 1.9 + vec3(0.0, 2.1, 4.2));
		sum += color * (smoothstep(1.0, 0.90, off) * 0.35 + 0.65 * exp(-square((off - 0.92) / 0.10))) * 0.12;
	}
	vec2 beside = (at - sun) * wide;
	sum += vec3(1.0, 0.80, 0.55) * exp(-abs(beside.y) * 130.0) * exp(-abs(beside.x) * 3.2) * 0.35;
	float ring = length(beside);
	sum += (0.5 + 0.5 * cos((ring - 0.36) * 42.0 + vec3(0.0, 2.1, 4.2))) * exp(-square((ring - 0.36) / 0.035)) * 0.05;
	return sum * seen * sunLight() * 0.22 * LENS_FLARE / 100.0;
}
