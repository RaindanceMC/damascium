// A strip around the camera, as high in each direction as edge.csh wants it
#include "slices.glsl"

uniform mat4 ToScreen; // from the camera

const float OVERLAP = 0.05; // of a slice, so that no pixel falls between two

void main() {
	int slice = gl_VertexID / 6;
	int corner = 0xDA4 >> 2 * (gl_VertexID % 6) & 3;
	if (lowest[slice] > highest[slice]) {
		gl_Position = vec4(0.0, 0.0, 0.0, 1.0);
		return;
	}
	float turn = (float(slice) + ((corner & 1) == 0 ? -OVERLAP : 1.0 + OVERLAP)) / PER_TURN;
	float slope = float((corner & 2) == 0 ? lowest[slice] : highest[slice]) / STEPS;
	vec4 place = ToScreen * vec4(cos(turn), slope, sin(turn), 0.0);
	// The depth comes later, and nothing is too near or too far away
	gl_Position = vec4(place.xy, 0.0, place.w);
}
