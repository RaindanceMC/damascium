package de.raindancer118.damascium.shaders;

import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** A vertex and a fragment shader of a pack, maybe with more in between, and how to draw with them. */
public final class Program {
	/** For the oldest packs, which only have fragment shaders. */
	private static final String DEFAULT_VERTEX = """
			#version 120
			void main() {
				gl_Position = ftransform();
				gl_TexCoord[0] = gl_TextureMatrix[0] * gl_MultiTexCoord0;
				gl_TexCoord[1] = gl_TextureMatrix[1] * gl_MultiTexCoord1;
				gl_TexCoord[2] = gl_TextureMatrix[1] * gl_MultiTexCoord2;
				gl_FrontColor = gl_Color;
			}
			""";

	/** How the packs that come from Complementary put a gray in the place of a texture: vec4 colorP = vec4(vec3(0.85), glColor.a) */
	private static final Pattern STAND_IN = Pattern.compile("vec4\\(vec3\\([\\d.]+\\),\\w+\\.a\\)");

	/** Like its files without the ending, e.g. "gbuffers_water". */
	public final String name;
	/** The color buffer that each output of the fragment shader goes to. */
	public final int[] drawBuffers;
	/** Color buffers that need mipmaps before the program runs. */
	public final int[] mipmaps;
	public final PackProperties.Viewport viewport;
	/** Null if the pack leaves it to the game, the same for the blending. */
	public final AlphaTest alphaTest;
	public final Blend blend;
	/** By color buffer, these count more than {@link #blend}. */
	public final Map<Integer, Blend> bufferBlends;
	/** Color buffers that are swapped after the program or not, no matter if it writes them. */
	public final Map<Integer, Boolean> flips;
	/** By {@link Stage}, null for the ones it does not have. */
	final Preprocessor.Result[] sources;
	final List<Directives.Constant> constants;
	private final Warnings warnings;

	Program(String name, Preprocessor.Result[] sources, Blend usualBlend, PackProperties properties, Warnings warnings) {
		this.name = name;
		this.warnings = warnings;
		this.sources = sources;
		if (sources[Stage.VERTEX.ordinal()] == null) {
			sources[Stage.VERTEX.ordinal()] = Preprocessor.glsl(Unit.glsl(SourceFile.of("default.vsh", DEFAULT_VERTEX), warnings), null,
					new Macros(), warnings);
		}
		var fragment = sources[Stage.FRAGMENT.ordinal()].tokens();
		drawBuffers = Directives.drawBuffers(fragment, warnings, name);
		constants = Directives.constants(fragment);
		mipmaps = Directives.mipmaps(constants);
		viewport = properties.viewports.getOrDefault(name, PackProperties.Viewport.FULL);
		alphaTest = properties.alphaTests.get(name);
		blend = properties.blends.getOrDefault(name, usualBlend);
		bufferBlends = properties.bufferBlends.getOrDefault(name, Map.of());
		flips = properties.flips.getOrDefault(name, Map.of());
	}

	/** Whether triangles are made after the vertex shader, see {@link Shader#reshapes}. */
	public boolean reshapes() {
		return sources[Stage.GEOMETRY.ordinal()] != null;
	}

	/** Whether its fragment shader has a color of its own instead of the texture, so that the texture must not be in gl_Color as well. */
	public boolean standsInForTexture() {
		var text = new StringBuilder();
		sources[Stage.FRAGMENT.ordinal()].tokens().forEach(token -> text.append(token.text()));
		return STAND_IN.matcher(text).find();
	}

	/**
	 * Builds the GLSL for the driver. The same program can be translated for different inputs.
	 *
	 * @param usual the alpha test of what is drawn, the pack may have its own
	 */
	public Shader translate(Inputs inputs, AlphaTest usual) {
		if (inputs.unwidened != null && name.equals(ProgramId.LINE.file)) {
			inputs = inputs.unwidened;
		}
		return Translator.translate(name, sources, inputs, alphaTest == null ? usual : alphaTest, warnings);
	}
}
