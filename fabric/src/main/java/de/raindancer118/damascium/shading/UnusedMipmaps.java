package de.raindancer118.damascium.shading;

import de.raindancer118.damascium.shaders.Shader;
import java.util.regex.Pattern;

/**
 * Finds out which smaller sizes of the color buffers nobody looks at, although a program has asked for them. It has to be told everything
 * in the order of the picture. See docs/proof/shading.md, 16.
 */
final class UnusedMipmaps {
	/** How a program looks at a texture. */
	enum Look {
		/** Only at the full size, whatever the uniforms say. */
		NONE,
		/** As far as the filter of the texture lets it, which is back to the full size when the picture ends. */
		FILTERED,
		/** Maybe even without the filter. */
		ANY
	}

	/** The smaller sizes from when a program asked for them until the next one does. */
	final class Made {
		private final int buffer;
		private boolean isSeen;

		private Made(int buffer) {
			this.buffer = buffer;
		}

		boolean isNeeded() {
			return isSeen || always[buffer];
		}
	}

	private static final Pattern DECLARATION = Pattern.compile(".*\\buniform\\s+(?:(?:lowp|mediump|highp)\\s+)?[iu]?sampler\\w+\\s+",
			Pattern.DOTALL);
	private static final Pattern CALL = Pattern.compile("(?:.*\\W)?(\\w+)\\s*\\(\\s*", Pattern.DOTALL);
	private static final Pattern ZERO = Pattern.compile("0+(?:\\.0*)?[uUfF]?|\\.0+[fF]?");
	/** Longer than a declaration or the name of a function can be. */
	private static final int BEFORE_CHARACTERS = 100;
	/** The argument with the size in the functions that have one. */
	private static final int SIZE_ARGUMENT = 2;

	/** The smaller sizes that each texture has right now, null for none. First index: 1 for the second textures. */
	private final Made[][] last;
	/** By buffer, whether somebody may look at them without the filter. */
	private final boolean[] always;

	UnusedMipmaps(int buffers) {
		last = new Made[2][buffers];
		always = new boolean[buffers];
	}

	/** A program has asked for the smaller sizes of a texture. */
	Made make(int buffer, boolean second) {
		return last[second ? 1 : 0][buffer] = new Made(buffer);
	}

	/** @param second by buffer, which of the two textures it reads */
	void read(Shader shader, boolean[] second) {
		for (var sampler : shader.samplers) {
			int buffer = TextureUnits.color(sampler.name());
			if (buffer >= 0 && buffer < always.length) {
				for (String source : shader.sources.values()) {
					read(buffer, second[buffer], look(source, sampler.name()));
				}
			}
		}
	}

	void read(int buffer, boolean second, Look look) {
		always[buffer] |= look == Look.ANY;
		var made = last[second ? 1 : 0][buffer];
		if (made != null) {
			made.isSeen |= look != Look.NONE;
		}
	}

	/** @return the closest look that the source takes at a sampler */
	static Look look(String source, String sampler) {
		var look = Look.NONE;
		var places = Pattern.compile("\\b" + Pattern.quote(sampler) + "\\b").matcher(source);
		while (places.find() && look != Look.ANY) {
			var before = source.substring(Math.max(0, places.start() - BEFORE_CHARACTERS), places.start());
			if (DECLARATION.matcher(before).matches()) {
				continue;
			}
			var call = CALL.matcher(before);
			var here = call.matches() ? look(call.group(1), source, places.end()) : Look.ANY;
			look = here.compareTo(look) > 0 ? here : look;
		}
		return look;
	}

	/** @param behind the end of the first argument, which is the sampler */
	private static Look look(String function, String source, int behind) {
		return switch (function) {
			case "textureSize", "textureGather", "textureGatherOffset", "textureGatherOffsets" -> Look.NONE;
			case "texelFetch", "texelFetchOffset" -> isFullSize(source, behind) ? Look.NONE : Look.ANY;
			case "textureLod", "textureLodOffset" -> isFullSize(source, behind) ? Look.NONE : Look.FILTERED;
			case "texture", "textureOffset", "textureGrad", "textureGradOffset", "textureProj", "textureProjOffset", "textureProjLod" ->
				Look.FILTERED;
			default -> Look.ANY;
		};
	}

	/**
	 * @param behind the end of the first argument
	 * @return whether the third one is a plain zero
	 */
	private static boolean isFullSize(String source, int behind) {
		int depth = 0;
		int argument = 0;
		int start = behind;
		for (int i = behind; i < source.length(); i++) {
			char at = source.charAt(i);
			if (depth == 0 && (at == ',' || at == ')')) {
				if (argument++ == SIZE_ARGUMENT) {
					return ZERO.matcher(source.substring(start, i).trim()).matches();
				}
				if (at == ')') {
					return false;
				}
				start = i + 1;
			}
			if (at == '(' || at == '[') {
				depth++;
			} else if (at == ')' || at == ']') {
				depth--;
			}
		}
		return false;
	}
}
