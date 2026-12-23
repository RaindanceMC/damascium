// Says the colors of a finished picture in the numbers of another monitor.
uniform sampler2D Picture;
uniform vec4 Rows[3];
// The power that the monitor raises its numbers to, 0 for the curve of sRGB
uniform float Curve;

out vec4 color;

void main() {
	vec4 from = texelFetch(Picture, ivec2(gl_FragCoord.xy), 0);
	vec3 light = mix(from.rgb / 12.92, pow((from.rgb + 0.055) / 1.055, vec3(2.4)), greaterThan(from.rgb, vec3(0.04045)));
	light = clamp(vec3(dot(Rows[0].rgb, light), dot(Rows[1].rgb, light), dot(Rows[2].rgb, light)), 0.0, 1.0);
	vec3 bent = Curve == 0.0
		? mix(light * 12.92, 1.055 * pow(light, vec3(1.0 / 2.4)) - 0.055, greaterThan(light, vec3(0.0031308)))
		: pow(light, vec3(1.0 / Curve));
	color = vec4(bent, from.a);
}
