// How dark a block is next to an edge with solid ones, from the edge to one block away: all of it up to there. See docs/proof/horizon.md, 5
vec2 farDarkUpTo(vec2 away) {
	vec2 near = min(away, 1.0);
	return near - 0.5 * near * near;
}

// How much light the blocks around a face take from a part of it, which has the given size around the given place. See Edges
float farDarkness(uint edges, vec2 place, vec2 size, vec2 whole) {
	vec2 low = clamp(place - 0.5 * size, vec2(0.0), whole - 1e-3);
	vec2 high = clamp(place + 0.5 * size, low + 1e-3, whole);
	vec2 first = (farDarkUpTo(high) - farDarkUpTo(low)) / (high - low);
	vec2 last = (farDarkUpTo(whole - low) - farDarkUpTo(whole - high)) / (high - low);
	vec4 sides = vec4(edges & 1u, edges >> 1 & 1u, edges >> 2 & 1u, edges >> 3 & 1u);
	vec4 corners = vec4(edges >> 4 & 1u, edges >> 5 & 1u, edges >> 6 & 1u, edges >> 7 & 1u);
	vec4 atCorners = vec4(first.x, last.x, first.x, last.x) * vec4(first.yy, last.yy);
	return 0.4 * dot(sides, vec4(first.x, last.x, first.y, last.y)) + 0.2 * dot(corners - sides.xyxy - sides.zzww, atCorners);
}
