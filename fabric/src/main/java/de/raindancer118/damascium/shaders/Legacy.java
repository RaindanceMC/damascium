// Which old names have to go comes from Iris (CommonTransformer, CompatibilityTransformer, LGPL-3.0, https://github.com/IrisShaders/Iris).
package de.raindancer118.damascium.shaders;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** What core profile GLSL calls differently or does not know any more. */
final class Legacy {
	/** Old texture functions with their new names. */
	private static final Map<String, String> FUNCTIONS = new HashMap<>();
	/** Old packs may use these as names, by now they mean something. */
	private static final Set<String> RESERVED = Set.of("sample", "buffer", "shared", "patch", "precise", "subroutine", "coherent",
			"volatile", "restrict", "readonly", "writeonly", "resource", "common", "partition", "active", "filter", "smooth", "flat",
			"noperspective", "centroid", "input", "output", "double", "half", "fixed", "superp", "texture");
	/** What a pack may define itself without knowing that it exists by now. */
	private static final Set<String> MODERN = new HashSet<>(List.of("texture", "texelFetch", "textureSize"));
	/** Everything with gl_ that core profile still has. */
	private static final Set<String> BUILT_IN = Set.of("gl_Position", "gl_PointSize", "gl_ClipDistance", "gl_CullDistance", "gl_VertexID",
			"gl_InstanceID", "gl_DrawID", "gl_DrawIDARB", "gl_BaseVertex", "gl_BaseVertexARB", "gl_BaseInstance", "gl_BaseInstanceARB",
			"gl_in", "gl_out", "gl_PerVertex", "gl_PrimitiveID", "gl_PrimitiveIDIn", "gl_InvocationID", "gl_Layer", "gl_ViewportIndex",
			"gl_PatchVerticesIn", "gl_TessCoord", "gl_TessLevelOuter", "gl_TessLevelInner", "gl_FragCoord", "gl_FrontFacing",
			"gl_PointCoord", "gl_SampleID", "gl_SamplePosition", "gl_SampleMask", "gl_SampleMaskIn", "gl_HelperInvocation", "gl_FragDepth",
			"gl_NumWorkGroups", "gl_WorkGroupSize", "gl_WorkGroupID", "gl_LocalInvocationID", "gl_GlobalInvocationID",
			"gl_LocalInvocationIndex", "gl_DepthRange", "gl_DepthRangeParameters", "gl_NumSamples");

	static {
		for (String shape : List.of("1D", "2D", "3D", "Cube", "2DRect", "1DArray", "2DArray")) {
			for (String ending : List.of("", "Proj", "Lod", "ProjLod", "Grad", "ProjGrad", "Offset", "ProjOffset", "LodOffset",
					"ProjLodOffset", "GradOffset", "ProjGradOffset")) {
				for (String maker : List.of("", "ARB", "EXT")) {
					FUNCTIONS.put("texture" + shape + ending + maker, "texture" + ending);
					FUNCTIONS.put("shadow" + shape + ending + maker, "texture" + ending);
				}
				MODERN.add("texture" + ending);
			}
			FUNCTIONS.put("texelFetch" + shape, "texelFetch");
			FUNCTIONS.put("texelFetch" + shape + "Offset", "texelFetchOffset");
			FUNCTIONS.put("textureSize" + shape, "textureSize");
		}
		// These two exist by now with another meaning
		FUNCTIONS.keySet().removeAll(MODERN);
	}

	private Legacy() {}

	/** The new name of a texture function, or null. */
	static String function(String name) {
		return name.startsWith("tex") || name.startsWith("shadow") ? FUNCTIONS.get(name) : null;
	}

	/** Old shadow functions gave four times the same number, the new ones give one. */
	static boolean isShadow(String function) {
		return function.startsWith("shadow");
	}

	static boolean isReserved(String name) {
		return RESERVED.contains(name);
	}

	static boolean isModernFunction(String name) {
		return MODERN.contains(name);
	}

	static boolean isBuiltIn(String name) {
		return BUILT_IN.contains(name) || name.startsWith("gl_Max") || name.startsWith("gl_Min") || name.startsWith("gl_Subgroup");
	}
}
