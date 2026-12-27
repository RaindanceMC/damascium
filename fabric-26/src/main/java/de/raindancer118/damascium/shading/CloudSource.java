package de.raindancer118.damascium.shading;

import de.raindancer118.damascium.shaders.Inputs;
import de.raindancer118.damascium.shaders.Matrices;

/** The clouds of Minecraft for a pack. They come as a list of faces with three bytes each: the cell along x and z, and which side it is. */
final class CloudSource {
	/** Where Minecraft's numbers for all clouds are, and the matrices. Packs use none so high. */
	static final int INFO = 29;
	private static final int VERSION = 430;
	/** Each digit of a side is a corner, with one bit for each axis. */
	private static final String FACES = """
			layout(std430, binding = %d) readonly buffer iris_CloudFaces { int iris_cloudFaces[]; };
			layout(std140, binding = %d) uniform iris_CloudInfo { vec4 iris_CloudColor; vec3 iris_CloudOffset; vec3 iris_CellSize; };
			const int iris_corners[6] = int[](0x0451, 0x3762, 0x1320, 0x4675, 0x0264, 0x5731);
			const float iris_shades[6] = float[](0.7, 1.0, 0.8, 0.8, 0.9, 0.9);
			const vec3 iris_normals[6] = vec3[](vec3(0, -1, 0), vec3(0, 1, 0), vec3(0, 0, -1), vec3(0, 0, 1), vec3(-1, 0, 0), vec3(1, 0, 0));
			int iris_byte(int at) { return bitfieldExtract(iris_cloudFaces[at >> 2], (at & 3) * 8, 8); }
			int iris_side = iris_byte(gl_VertexID / 4 * 3 + 2);
			int iris_facing = iris_side & 7;
			vec3 iris_cloudPlace() {
				int number = (iris_side & 16) != 0 ? 3 - (gl_VertexID & 3) : gl_VertexID & 3;
				int corner = iris_corners[iris_facing] >> number * 4 & 7;
				vec3 cell = vec3(iris_byte(gl_VertexID / 4 * 3) * 2 + (iris_side >> 7 & 1), 0, iris_byte(gl_VertexID / 4 * 3 + 1) * 2 + (iris_side >> 6 & 1));
				return (cell + vec3(corner & 1, corner >> 1 & 1, corner >> 2)) * iris_CellSize + iris_CloudOffset;
			}
			vec4 iris_cloudColor() { return vec4(iris_CloudColor.rgb * iris_shades[(iris_side & 32) != 0 ? 1 : iris_facing], iris_CloudColor.a); }
			""";

	private CloudSource() {}

	static Inputs inputs() {
		var inputs = new Inputs(VERSION, Matrices.DECLARATIONS + FACES.formatted(Sources.VERTICES, INFO))
				.vertex("gl_Vertex", "vec3", "iris_cloudPlace()")
				.vertex("gl_Color", "vec4", "iris_cloudColor()")
				.vertex("gl_Normal", "vec3", "iris_normals[iris_facing]")
				.vertex("gl_MultiTexCoord0", "vec2", "vec2(0.5)")
				.vertex("gl_MultiTexCoord1", "ivec2", "ivec2(240)")
				.vertex("vaUV1", "ivec2", "ivec2(0, 10)")
				.vertex("mc_Entity", "vec4", "vec4(0, 0, 0, 1)")
				.vertex("mc_midTexCoord", "vec4", "vec4(0.5, 0.5, 0, 1)")
				.vertex("at_tangent", "vec4", "vec4(1, 0, 0, 1)")
				.vertex("at_midBlock", "vec4", "vec4(0)")
				.everywhere("gl_ModelViewMatrix", "mat4", "iris_ModelViewMat")
				.everywhere("gl_NormalMatrix", "mat3", "mat3(iris_ModelViewMat)")
				.everywhere("gl_TextureMatrix[0]", "mat4", "iris_TextureMat")
				.pass("entityColor", "vec4", "vec4(0)");
		Sources.projection(inputs);
		return inputs;
	}
}
