package de.raindancer118.damascium.shaders;

/**
 * GLSL for the values that Minecraft gives to each of its draws. Since 1.21.6 they are in buffers, which are bound where packs have
 * nothing.
 */
public final class Matrices {
	/** Of the buffers. */
	public static final int TRANSFORMS = 30;
	public static final int PROJECTION = 31;
	public static final String DECLARATIONS = """
			layout(std140, binding = 30) uniform iris_Transforms {
				mat4 iris_ModelViewMat; vec4 iris_ColorModulator; vec3 iris_ChunkOffset; mat4 iris_TextureMat;
			};
			layout(std140, binding = 31) uniform iris_Projection { mat4 iris_ProjMat; };
			mat3 iris_NormalMat = transpose(inverse(mat3(iris_ModelViewMat)));
			mat4 iris_ModelViewMatInverse = inverse(iris_ModelViewMat);
			mat4 iris_ProjMatInverse = inverse(iris_ProjMat);
			""";
	/** For {@link Inputs#lines}. Each corner has its own. */
	static final String LINE_WIDTH = "in float iris_LineWidth;\n";
	/** Of GLSL, for all of them. */
	static final int VERSION = 430;

	private Matrices() {}
}
