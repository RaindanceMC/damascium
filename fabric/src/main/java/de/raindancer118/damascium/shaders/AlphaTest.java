package de.raindancer118.damascium.shaders;

import java.util.Map;

/**
 * Which pixels stay. Core OpenGL has no alpha test any more, so the {@link Translator} writes it into the shader.
 *
 * @param operator like ">", an empty text keeps no pixel at all, null keeps all of them
 * @param limit what the alpha is compared with, not a number for the alpha of the vertex
 */
public record AlphaTest(String operator, float limit) {
	/** Every pixel stays. */
	public static final AlphaTest OFF = new AlphaTest(null, 0);
	/** Only what is completely invisible goes. */
	public static final AlphaTest VISIBLE = new AlphaTest(">", 0.0001F);
	/** For everything with holes in its texture. */
	public static final AlphaTest CUTOUT = new AlphaTest(">", 0.1F);

	/** The value of {@link Inputs#pass} that {@link #VERTEX} compares with. */
	public static final String VERTEX_ALPHA = "iris_vertexAlpha";
	/** Against the alpha of the vertex, this is how a dying dragon dissolves. */
	public static final AlphaTest VERTEX = new AlphaTest(">", Float.NaN);

	private static final Map<String, AlphaTest> FUNCTIONS = Map.of("NEVER", new AlphaTest("", 0), "ALWAYS", OFF, "GL_ALWAYS", OFF);
	private static final Map<String, String> OPERATORS = Map.of("LESS", "<", "EQUAL", "==", "LEQUAL", "<=", "GREATER", ">", "NOTEQUAL",
			"!=", "GEQUAL", ">=");

	/** "off", "false" or something like "GREATER 0.1", null for anything else. */
	static AlphaTest of(String text) {
		if (text.equals("off") || text.equals("false")) {
			return OFF;
		}
		String[] words = text.split("\\s+");
		if (FUNCTIONS.containsKey(words[0])) {
			return FUNCTIONS.get(words[0]);
		}
		String operator = OPERATORS.get(words[0]);
		try {
			return operator == null || words.length < 2 ? null : new AlphaTest(operator, Float.parseFloat(words[1]));
		} catch (NumberFormatException broken) {
			return null;
		}
	}
}
