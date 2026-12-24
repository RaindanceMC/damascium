package de.raindancer118.damascium.shaders;

/** A compute shader of a pack. */
public final class Compute {
	/** Like its file without the ending, e.g. "composite1_a". */
	public final String name;
	/** How many groups run, null if that depends on the screen. */
	public final int[] groups;
	/** Which part of the screen the invocations cover, only counts without {@link #groups}. */
	public final float[] screen;
	/** Or null. */
	public final PackProperties.Indirect indirect;
	private final Preprocessor.Result source;
	private final Warnings warnings;

	Compute(String name, Preprocessor.Result source, PackProperties properties, Warnings warnings) {
		this.name = name;
		this.source = source;
		this.warnings = warnings;
		indirect = properties.indirects.get(name);
		int[] groups = null;
		float[] screen = {1, 1};
		for (var constant : Directives.constants(source.tokens())) {
			try {
				if (constant.type().equals("ivec3") && constant.name().equals("workGroups")) {
					float[] numbers = constant.vector(3);
					groups = new int[] {(int) numbers[0], (int) numbers[1], (int) numbers[2]};
				} else if (constant.type().equals("vec2") && constant.name().equals("workGroupsRender")) {
					screen = constant.vector(2);
				}
			} catch (IllegalArgumentException broken) {
				warnings.add("Cannot use " + constant.name() + " = " + constant.value() + " in " + name);
			}
		}
		this.groups = groups;
		this.screen = screen;
	}

	/** Builds the GLSL for the driver. */
	public Shader translate() {
		var sources = new Preprocessor.Result[Stage.values().length];
		sources[Stage.COMPUTE.ordinal()] = source;
		return Translator.translate(name, sources, new Inputs(430, ""), AlphaTest.OFF, warnings);
	}
}
