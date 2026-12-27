package de.raindancer118.damascium.shaders;

/** GLSL for the values that Minecraft gives to each of its draws. */
public final class Matrices {
	public static final String DECLARATIONS = """
			uniform mat4 iris_ModelViewMat; uniform mat4 iris_ModelViewMatInverse; uniform mat4 iris_ProjMat; uniform mat4 iris_ProjMatInverse;
			uniform mat4 iris_TextureMat; uniform mat3 iris_NormalMat; uniform vec4 iris_ColorModulator; uniform vec3 iris_ChunkOffset;
			""";
	/** For {@link Inputs#lines}. */
	static final String LINE_WIDTH = "uniform float iris_LineWidth;\n";
	/** Of GLSL, for all of them. */
	static final int VERSION = 330;

	private Matrices() {}
}
