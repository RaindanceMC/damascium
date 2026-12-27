// Half the width, slightly blurred
uniform sampler2D Picture;
uniform vec2 Pixel;
#include "blur.glsl"

in vec2 at;

out vec4 color;

void main() {
	color = vec4(shrunk(Picture, vec2(at.x, 1.0 - at.y), Pixel), 1.0);
}
