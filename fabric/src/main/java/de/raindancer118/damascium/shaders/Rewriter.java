// The rules follow Iris (pipeline.transform, LGPL-3.0, https://github.com/IrisShaders/Iris), but work on tokens instead of a syntax tree.
package de.raindancer118.damascium.shaders;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Turns the code of one stage into core profile GLSL, token by token: old names, old texture functions, and words that mean something else
 * by now. It starts with what the {@link Declarations} need and follows every name that it finds in there.
 */
final class Rewriter {
	/** How many old names and functions may lie inside each other. */
	private static final int DEEPEST = 100;
	/** Since this version a "const" may hold what only turns out when the shader runs. */
	private static final int CONST_IS_READ_ONLY = 420;
	private static final int TEXTURE_MATRICES = 8;
	private static final Token OPEN = new Token(Token.SYMBOL, "(", Token.NONE);
	private static final Token CLOSE = new Token(Token.SYMBOL, ")", Token.NONE);
	private static final List<Token> FTRANSFORM = Lexer.list("gl_ModelViewProjectionMatrix * gl_Vertex");
	/** What stands behind "fract(" in the waves that {@link #WATER_WAVE} repairs. */
	private static final List<String> BROKEN_WATER_WAVE = List.of("worldpos", ".", "y", "+", "0.001", ")");
	private static final List<Token> WATER_WAVE = Lexer.list("(worldpos.y + 0.01)");
	private static final Map<String, List<Token>> FOG = Map.of("color", Lexer.list("iris_FogColor"), "density",
			Lexer.list("iris_FogDensity"), "start", Lexer.list("iris_FogStart"), "end", Lexer.list("iris_FogEnd"), "scale",
			Lexer.list("(1.0 / (iris_FogEnd - iris_FogStart))"));

	private final Stage stage;
	private final String place;
	private final int version;
	/** Whether the pack calculates which output it writes, then all of them are one array. */
	private final boolean outputArray;
	private final Names names;
	private final Declarations declarations;
	private final StageValues values;
	private final Warnings warnings;
	/** Every "const" of the function that is being read and kept the word. */
	private final Set<String> localConstants = new HashSet<>();

	Rewriter(Stage stage, String place, int version, boolean outputArray, Names names, Declarations declarations, StageValues values,
			Warnings warnings) {
		this.stage = stage;
		this.place = place;
		this.version = version;
		this.outputArray = outputArray;
		this.names = names;
		this.declarations = declarations;
		this.values = values;
		this.warnings = warnings;
	}

	/** Rewrites everything that is needed, and what that needs, until nothing new comes up. */
	void rewriteNeeded() {
		for (var index = declarations.nextUnread(); index != null; index = declarations.nextUnread()) {
			var item = declarations.get(index);
			localConstants.clear();
			for (var token : item.qualifiers()) {
				if (token.isName()) {
					declarations.need(token.text());
				}
			}
			declarations.replace(index,
					new Item(item.kind(), item.qualifiers(), rewritten(item.type()), item.name(), rewritten(item.rest())));
		}
	}

	private List<Token> rewritten(List<Token> in) {
		if (in.isEmpty()) {
			return in;
		}
		var out = new ArrayList<Token>(in.size() + 16);
		rewrite(in, out);
		return out;
	}

	void rewrite(List<Token> in, List<Token> out) {
		rewrite(in, 0, in.size(), out, 0);
	}

	private void rewrite(List<Token> in, int from, int to, List<Token> out, int depth) {
		if (depth > DEEPEST) {
			throw new PackException("Too many calls inside each other in " + place);
		}
		for (int i = from; i < to; i++) {
			var token = in.get(i);
			boolean call = i + 1 < to && in.get(i + 1).is("(");
			if (!token.isName()) {
				out.add(token);
			} else if (i > from && in.get(i - 1).is(".")) {
				out.add(call ? token : token.named(Names.ofMember(token.text())));
			} else if (token.text().startsWith("gl_")) {
				i = builtIn(in, i, to, out, depth);
			} else if (token.is("const") && version < CONST_IS_READ_ONLY && !staysConstant(in, i + 1, to)) {
				continue;
			} else if (call) {
				i = call(in, i, to, out, depth);
			} else {
				// A word like "sample" in front of a name is what it is by now
				boolean qualifier = i + 1 < to && in.get(i + 1).isName();
				addNeeded(qualifier ? token : token.named(names.ofVariable(token.text())), out);
			}
		}
	}

	private void addNeeded(Token name, List<Token> out) {
		out.add(name);
		values.need(name.text());
	}

	/** Puts the value of an old name in its place, in parentheses. */
	private void addValue(List<Token> value, int gap, List<Token> out, int depth) {
		out.add(OPEN.behind(gap));
		rewrite(value, 0, value.size(), out, depth + 1);
		out.add(CLOSE);
	}

	/**
	 * Rewrites the name of a function that is called, for old shadow functions the whole call.
	 *
	 * @return the last token that was used for it
	 */
	private int call(List<Token> in, int i, int to, List<Token> out, int depth) {
		var token = in.get(i);
		String name = token.text();
		if (names.isFunction(name)) {
			addNeeded(token.named(names.ofFunction(name)), out);
			return i;
		}
		if (name.equals("ftransform")) {
			addValue(FTRANSFORM, token.gap(), out, depth);
			return i + 2;
		}
		if (name.equals("EmitVertex") && stage == Stage.GEOMETRY) {
			addNeeded(token.named("iris_EmitVertex"), out);
			return i;
		}
		String modern = Legacy.function(name);
		if (modern == null) {
			addNeeded(token, out);
			if (name.equals("fract") && stage == Stage.VERTEX && isWaterWave(in, i + 2, to)) {
				// Iris repairs the waves of some packs with this, they would tear at the borders of blocks
				out.addAll(WATER_WAVE);
				return i + WATER_WAVE.size();
			}
			return i;
		}
		if (!Legacy.isShadow(name)) {
			out.add(token.named(modern));
			return i;
		}
		int end = Math.min(Item.close(in, i + 1), to);
		out.add(token.named("vec4"));
		out.add(OPEN);
		out.add(new Token(Token.NAME, modern, Token.NONE));
		rewrite(in, i + 1, end, out, depth + 1);
		out.add(CLOSE);
		out.add(CLOSE);
		return end;
	}

	private static boolean isWaterWave(List<Token> in, int at, int to) {
		if (at + BROKEN_WATER_WAVE.size() > to) {
			return false;
		}
		for (int i = 0; i < BROKEN_WATER_WAVE.size(); i++) {
			if (!in.get(at + i).is(BROKEN_WATER_WAVE.get(i))) {
				return false;
			}
		}
		return true;
	}

	/**
	 * Replaces a name that begins with gl_.
	 *
	 * @return the last token that was used for it
	 */
	private int builtIn(List<Token> in, int i, int to, List<Token> out, int depth) {
		var token = in.get(i);
		switch (token.text()) {
			case "gl_FragColor", "gl_FragData" -> {
				return output(in, i, out);
			}
			case "gl_TexCoord", "gl_FrontColor", "gl_BackColor", "gl_FrontSecondaryColor", "gl_BackSecondaryColor", "gl_FogFragCoord",
					"gl_ClipVertex" ->
				addNeeded(token.named(token.text().replace("gl_", "iris_")), out);
			case "gl_Color", "gl_SecondaryColor" -> {
				if (stage == Stage.FRAGMENT) {
					addNeeded(token.named(token.text().replace("gl_", "iris_Front")), out);
				} else {
					addBuiltIn(token, token.text(), out, depth);
				}
			}
			case "gl_Fog" -> {
				var value = i + 2 < to ? FOG.get(in.get(i + 2).text()) : null;
				if (value != null) {
					addValue(value, token.gap(), out, depth);
					return i + 2;
				}
				addBuiltIn(token, token.text(), out, depth);
			}
			case "gl_TextureMatrix" -> {
				if (hasIndex(in, i, to)) {
					addBuiltIn(token, textureMatrix(OutputLocations.index(in.get(i + 2))), out, depth);
					return i + 3;
				}
				addTextureMatrices(out, depth);
			}
			default -> addBuiltIn(token, token.text(), out, depth);
		}
		return i;
	}

	/** Whether a plain number in brackets follows, like in "gl_FragData[2]". */
	static boolean hasIndex(List<Token> tokens, int name, int to) {
		return name + 3 < to && tokens.get(name + 1).is("[") && tokens.get(name + 2).kind() == Token.NUMBER && tokens.get(name + 3).is("]");
	}

	private int output(List<Token> in, int i, List<Token> out) {
		var token = in.get(i);
		boolean data = token.is("gl_FragData");
		if (outputArray) {
			addNeeded(token.named("iris_FragData"), out);
			if (!data) {
				out.addAll(Lexer.list("[0]"));
			}
			return i;
		}
		addNeeded(token.named("iris_FragData" + (data ? OutputLocations.index(in.get(i + 2)) : 0)), out);
		return data ? i + 3 : i;
	}

	private static String textureMatrix(int index) {
		return "gl_TextureMatrix[" + index + "]";
	}

	/** Nobody knows which one the pack takes, so all of them have to be there. */
	private void addTextureMatrices(List<Token> out, int depth) {
		out.addAll(Lexer.list("mat4[" + TEXTURE_MATRICES + "]("));
		for (int i = 0; i < TEXTURE_MATRICES; i++) {
			if (i > 0) {
				out.addAll(Lexer.list(","));
			}
			var value = values.builtIn(textureMatrix(i));
			rewrite(value, 0, value.size(), out, depth + 1);
		}
		out.add(CLOSE);
	}

	/** @param name the one of the token, maybe with its index */
	private void addBuiltIn(Token token, String name, List<Token> out, int depth) {
		boolean exists = Legacy.isBuiltIn(name);
		var value = exists ? null : values.builtIn(name);
		if (value != null) {
			addValue(value, token.gap(), out, depth);
			return;
		}
		if (!declarations.need(name) && !exists) {
			warnings.add(name + " in " + place + " does not exist any more");
		}
		out.add(token);
	}

	/**
	 * Before GLSL 4.20 a "const" needs a value that the compiler knows. Many packs also write it for values that just do not change.
	 *
	 * @param at behind the "const"
	 */
	private boolean staysConstant(List<Token> in, int at, int to) {
		var declared = new ArrayList<String>();
		boolean constant = true;
		boolean inValue = false;
		boolean parameter = true;
		int depth = 0;
		for (int i = at + 1; i < to; i++) {
			var token = in.get(i);
			if (token.kind() == Token.SYMBOL) {
				switch (token.text()) {
					case "(", "[", "{" -> depth++;
					case ")", "]", "}" -> depth--;
					case "=" -> {
						inValue |= depth == 0;
						parameter = false;
					}
					case "," -> inValue &= depth > 0;
					default -> {
					}
				}
				if (depth < 0 || token.is(";")) {
					break;
				}
			} else if (token.isName() && !inValue && depth == 0) {
				declared.add(token.text());
			} else if (token.isName() && inValue && !in.get(i - 1).is(".")) {
				boolean call = i + 1 < to && in.get(i + 1).is("(");
				constant &= call ? isConstantFunction(token.text()) : isConstantValue(token.text());
			}
		}
		if (parameter) {
			return true;
		}
		if (constant) {
			localConstants.addAll(declared);
		} else {
			declared.forEach(localConstants::remove);
		}
		return constant;
	}

	/** Those of GLSL are, except for the ones that read textures. */
	private boolean isConstantFunction(String name) {
		return !names.isFunction(name) && Legacy.function(name) == null && !Legacy.isModernFunction(name);
	}

	private boolean isConstantValue(String name) {
		boolean type = Type.of(name) != null || name.startsWith("mat");
		return type || localConstants.contains(name) || declarations.isConstant(name) || name.equals("true") || name.equals("false")
				|| name.startsWith("gl_Max");
	}
}
