#version 330 compatibility

uniform sampler2D gtexture;

in vec2 place;

void main() {
	if (textureLod(gtexture, place, 0.0).a < 0.1) {
		discard;
	}
}
