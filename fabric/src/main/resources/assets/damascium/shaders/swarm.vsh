// Leaves, drops, pieces and whatever else SwarmPainter draws. SwarmCorners does the same for shader packs
layout(location = 0) in vec3 Before;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec3 Now;
layout(location = 3) in uvec4 Look; // light of blocks and of the sky, alpha before, mode
layout(location = 4) in vec4 Picture; // left, top, right, bottom
layout(location = 5) in vec4 Sizes; // width and height before, and now
layout(location = 6) in vec3 AnglesBefore;
layout(location = 7) in vec3 AnglesNow;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec3 Origin;
uniform float PartialTick;
uniform int FogShape;
uniform sampler2D Sampler2;

const float LARGEST = 32.0;

out vec2 texCoord0;
out float vertexDistance;
flat out vec4 vertexColor;

mat3 turned(vec3 angles) {
	vec3 s = sin(angles);
	vec3 c = cos(angles);
	return mat3(c.x * c.z + s.x * s.y * s.z, c.y * s.z, -s.x * c.z + c.x * s.y * s.z, -c.x * s.z + s.x * s.y * c.z, c.y * c.z,
		s.x * s.z + c.x * s.y * c.z, s.x * c.y, -s.y, c.x * c.y);
}

void main() {
	vec3 middle = Origin + mix(Before, Now, PartialTick);
	vec2 size = mix(Sizes.xy, Sizes.zw, PartialTick) * LARGEST;
	vec3 way = AnglesNow - AnglesBefore;
	vec3 angles = (AnglesBefore + (way - floor(way + 0.5)) * PartialTick) * 6.2831853;
	int corner = gl_VertexID & 3;
	vec2 at = vec2(corner < 2 ? -1.0 : 1.0, corner == 0 || corner == 3 ? 1.0 : -1.0);
	float bright = 1.0;
	vec3 pos;
#ifdef CUBE
	mat3 own = turned(angles);
	int side = gl_VertexID >> 2;
	float far = (side & 1) == 0 ? 1.0 : -1.0;
	vec3 inside = side < 2 ? vec3(far, at.y, at.x) : side < 4 ? vec3(at.x, far, at.y) : vec3(at, far);
	vec3 outwards = own[side >> 1] * far;
	bright = dot(outwards * outwards, vec3(0.6, outwards.y > 0.0 ? 1.0 : 0.5, 0.8));
	pos = middle + own * (inside * size.xyx);
#else
	uint mode = Look.w;
	vec3 right;
	vec3 up;
	if (mode == 1u) {
		mat3 own = turned(angles);
		right = own[0];
		up = own[1];
		bright = 0.75 + 0.25 * abs(own[2].y);
	} else if (mode == 2u) {
		vec3 step = Now - Before;
		up = dot(step, step) < 1e-10 ? vec3(0.0, 1.0, 0.0) : normalize(step);
		right = cross(up, middle);
		right = dot(right, right) < 1e-10 ? vec3(1.0, 0.0, 0.0) : normalize(right);
	} else {
		right = vec3(ModelViewMat[0].x, ModelViewMat[1].x, ModelViewMat[2].x);
		up = vec3(ModelViewMat[0].y, ModelViewMat[1].y, ModelViewMat[2].y);
		if (mode == 3u) {
			right.y = 0.0;
			right = dot(right, right) < 1e-10 ? vec3(1.0, 0.0, 0.0) : normalize(right);
			up = vec3(0.0, 1.0, 0.0);
		} else {
			float s = sin(angles.z);
			float c = cos(angles.z);
			vec3 before = right;
			right = right * c + up * s;
			up = up * c - before * s;
		}
	}
	pos = middle + right * at.x * size.x + up * at.y * size.y;
#endif
	gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);
	texCoord0 = vec2(corner < 2 ? Picture.x : Picture.z, corner == 0 || corner == 3 ? Picture.y : Picture.w);
	vertexDistance = FogShape == 0 ? length(pos) : max(length(pos.xz), abs(pos.y));
	vertexColor = vec4(Color.rgb * bright, mix(float(Look.z) / 255.0, Color.a, PartialTick)) * texelFetch(Sampler2, ivec2(Look.xy), 0);
}
