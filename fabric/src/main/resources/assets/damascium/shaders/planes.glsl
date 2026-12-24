// Whether a box reaches into the space between Planes. They are normalized, so this is a distance in blocks. The margin is far more
// than any rounding
bool inView(vec3 low, vec3 high) {
	for (int i = 0; i < PlaneCount; i++) {
		vec3 corner = mix(low, high, greaterThan(Planes[i].xyz, vec3(0.0)));
		if (dot(Planes[i].xyz, corner) + Planes[i].w < -0.03) {
			return false;
		}
	}
	return true;
}
