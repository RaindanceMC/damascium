// What comes along a ray, for the programs that light the world with rays. They need sky.glsl, shadow.glsl and rays.glsl
uniform sampler3D facesLit;

// From light that goes from block to block to how bright the game would have it
vec3 glowLight(vec3 glow) {
	float most = max(glow.r, max(glow.g, glow.b));
	if (most < 0.003) {
		return vec3(0.0);
	}
	float level = saturate((14.0 + log(most) / 0.2231) / 15.0);
	return asTorch(glow / most) * torchLight(level);
}

// Of the sky, in a direction. Rays that leave the volume below the ground end in the dark: there the sun does not arrive either
vec3 skyBehind(vec3 scene, vec3 direction, vec3 sun) {
	if (!hasSkylight) {
		return skyLight() * 0.10;
	}
	float open = 1.0;
#if SHADOWS > 0
	open = sunAt(scene, direction, 1.0, 0.5);
	open = max(open, saturate(direction.y * 1.5 - 0.2) * float(eyeBrightnessSmooth.y) / 240.0);
#endif
	// Eyes get used to the night, see prepare.fsh
	vec3 light = skyAt(vec3(direction.x, max(direction.y, 0.0), direction.z), sun) * mix(2.4, 1.0, smoothstep(-0.18, 0.06, sun.y));
	return light * open * (direction.y < 0.0 ? 0.35 : 1.0);
}

vec3 faceLight(Hit hit) {
	return texelFetch(facesLit, faceAt(slotOf(hit.block), hit.side), 0).rgb;
}

vec3 arrivesAlong(vec3 from, vec3 direction, vec3 sun) {
	Hit hit;
	if (follow(from, direction, 256.0, THROUGH_GLASS | THROUGH_WATER, hit)) {
		return faceLight(hit) * hit.through;
	}
	return skyBehind(fromVolume(from + direction * hit.way), direction, sun) * hit.through;
}
