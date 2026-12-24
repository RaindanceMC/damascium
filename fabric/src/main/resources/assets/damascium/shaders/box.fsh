// Fills a rectangle with round corners and draws its edge, both smooth
uniform vec4 Box;
uniform float Radius;
uniform vec4 Fill;
uniform vec4 Edge;
uniform float EdgeWidth;

in vec2 at;

out vec4 color;

void main() {
	vec2 reach = Box.zw * 0.5;
	vec2 corner = abs(at - Box.xy - reach) - reach + Radius;
	float distance = length(max(corner, 0.0)) + min(max(corner.x, corner.y), 0.0) - Radius;
	float inside = clamp(0.5 - distance, 0.0, 1.0);
	float edge = EdgeWidth > 0.0 ? clamp(0.5 + distance + EdgeWidth, 0.0, 1.0) : 0.0;
	color = mix(Fill, Edge, edge);
	color.a *= inside;
}
