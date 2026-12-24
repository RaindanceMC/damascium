package de.raindancer118.damascium.lod;

import java.util.regex.Pattern;
import org.lwjgl.opengl.GL11C;

/** Packs fade LOD water in where vanilla water ends, but light and reflect it below vanilla water all the same. */
public final class WaterShader {
	private static final String DISTANCE = "max(length(playerPos.xz), abs(playerPos.y) * 2.0f)";
	private static final Pattern FADE = Pattern.compile(
			"float lengthCylinder = " + Pattern.quote(DISTANCE)
					+ ";\ncolor\\.a \\*= smoothstep\\(far \\* ([\\d.]+)f, far \\* ([\\d.]+)f, lengthCylinder\\);\n");
	/** Any write to alpha except multiplications and blends towards zero, which leave zero at zero. */
	private static final Pattern NEW_ALPHA = Pattern
			.compile("(?m)^color(?:\\.\\w*a\\w*)? *[-+/]?=(?! prevAlpha \\* | mix\\(color, vec4\\(.*, 0(?:\\.0f)?\\), )");
	private static final String END = "\niris_FragData0 = color;\n}";

	private WaterShader() {}

	/** Whether blending with these OpenGL factors leaves the image as it is when alpha is zero. */
	public static boolean zeroAlphaVanishes(int sourceColor, int targetColor, int targetAlpha) {
		return sourceColor == GL11C.GL_SRC_ALPHA && keepsTarget(targetColor) && keepsTarget(targetAlpha);
	}

	private static boolean keepsTarget(int factor) {
		return factor == GL11C.GL_ONE || factor == GL11C.GL_ONE_MINUS_SRC_ALPHA;
	}

	/**
	 * Ends the shader early where it would blend with an alpha of exactly zero. Depth is written as before, and a shader in which that
	 * cannot be told for sure is returned as it is.
	 */
	public static String skipInvisible(String fragment) {
		int main = fragment.indexOf("\nvoid main() {\n");
		var fade = FADE.matcher(fragment);
		if (main < 0 || !fade.find(main) || Float.parseFloat(fade.group(1)) >= Float.parseFloat(fade.group(2))) {
			return fragment;
		}
		String functions = fragment.substring(0, main);
		String before = fragment.substring(main, fade.start());
		String after = fragment.substring(fade.end());
		int start = before.lastIndexOf("discard;\n");
		if (start < 0 || !after.stripTrailing().endsWith(END) || !functions.contains("\nin vec3 playerPos;\n")
				|| functions.contains("discard") || after.contains("discard") || fragment.contains("gl_FragDepth")
				|| NEW_ALPHA.matcher(functions).find() || NEW_ALPHA.matcher(after).find()
				|| Pattern.compile("\\bout vec4 iris_FragData").matcher(functions).results().count() != 1) {
			return fragment;
		}
		start += main + "discard;\n".length();
		return fragment.substring(0, start) + "if (" + DISTANCE + " <= far * " + fade.group(1)
				+ "f) {\niris_FragData0 = vec4(0.0f);\nreturn;\n}\n" + fragment.substring(start);
	}
}
