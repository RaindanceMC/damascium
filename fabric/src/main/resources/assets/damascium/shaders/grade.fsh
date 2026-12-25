// The last touch to the picture of the world. See docs/proof/atmosphere.md, 5
uniform sampler2D Picture;
uniform sampler2D Light;
uniform vec2 Pixel;
uniform float Bloom;
uniform float Vividness;

out vec4 color;

void main() {
	vec4 from = texelFetch(Picture, ivec2(gl_FragCoord.xy), 0);
	vec3 seen = from.rgb;
	if (Bloom > 0.0) {
		vec3 light = min(texture(Light, gl_FragCoord.xy * Pixel).rgb * 0.36 * Bloom, 1.0);
		// Both are light, and light adds up. Nothing gets brighter than white
		seen = sqrt(1.0 - (1.0 - seen * seen) * (1.0 - light));
	}
	if (Vividness > 0.0) {
		float grey = dot(seen, vec3(0.2126, 0.7152, 0.0722));
		float most = max(seen.r, max(seen.g, seen.b));
		float colorful = most - min(seen.r, min(seen.g, seen.b));
		// What has little color gets more of it, what is full of it or dark stays
		seen = max(grey + (seen - grey) * (1.0 + 0.55 * Vividness * (1.0 - colorful) * smoothstep(0.05, 0.35, most)), 0.0);
		// Dark places stay as bright as they are
		float share = 0.35 * Vividness * smoothstep(0.12, 0.45, grey);
		seen = min(seen, 1.0);
		seen = mix(seen, seen * seen * (3.0 - 2.0 * seen), share);
		seen *= mix(vec3(1.0), mix(vec3(0.97, 1.0, 1.05), vec3(1.03, 1.0, 0.95), smoothstep(0.1, 0.8, grey)), Vividness);
	}
	color = vec4(min(seen, 1.0), from.a);
}
