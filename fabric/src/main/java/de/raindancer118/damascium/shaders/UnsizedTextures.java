package de.raindancer118.damascium.shaders;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** Finds the textures that a stage reads without saying which of their sizes, also in functions that only get them handed over. */
final class UnsizedTextures {
	private static final Set<String> READERS = Set.of("texture", "textureOffset", "textureProj", "textureProjOffset");

	private final List<Item> items;
	private final Set<String> uniforms;
	private final Set<String> found;
	/** Functions whose callers were looked at, each with one of its parameters. */
	private final Set<String> followed = new HashSet<>();

	/**
	 * @param items the whole stage
	 * @param found gets the names of the uniforms
	 */
	UnsizedTextures(List<Item> items, Set<String> found) {
		this.items = items;
		this.found = found;
		uniforms = items.stream().filter(item -> item.kind() == Item.Kind.VARIABLE && item.storage().equals("uniform")).map(Item::name)
				.collect(Collectors.toSet());
	}

	/** @throws PackException if one could be anything */
	void addOf(Item item) {
		var code = item.rest();
		for (int i = 0; i + 2 < code.size(); i++) {
			if (READERS.contains(code.get(i).text()) && code.get(i + 1).is("(")) {
				add(item, i + 2, code.get(i).text());
			}
		}
	}

	/** @param at where the texture stands that the reader gets */
	private void add(Item item, int at, String reader) {
		String name = item.rest().get(at).text();
		boolean isAlone = at + 1 < item.rest().size() && isEnd(item.rest().get(at + 1));
		int parameter = isAlone ? parameter(item, name) : -1;
		if (parameter >= 0) {
			follow(item.name(), parameter, parts(item.rest(), 0).size());
		} else if (isAlone && uniforms.contains(name)) {
			found.add(name);
		} else {
			throw new PackException("it calls " + reader + " with something unknown");
		}
	}

	/** @param parameters how many the function has, there may be others with the same name */
	private void follow(String function, int parameter, int parameters) {
		if (!followed.add(function + ' ' + parameter + ' ' + parameters)) {
			return;
		}
		for (var caller : items) {
			var code = caller.rest();
			for (int i = 0; i + 1 < code.size(); i++) {
				var arguments = code.get(i).is(function) && code.get(i + 1).is("(") ? parts(code, i + 1) : List.<Integer>of();
				if (arguments.size() == parameters) {
					add(caller, arguments.get(parameter), function);
				}
			}
		}
	}

	/** @return which parameter of the function has this name, or -1 */
	private static int parameter(Item item, String name) {
		if (item.kind() != Item.Kind.FUNCTION) {
			return -1;
		}
		var code = item.rest();
		var parameters = parts(code, 0);
		for (int i = 0; i < parameters.size(); i++) {
			for (int at = parameters.get(i); at + 1 < code.size() && !isEnd(code.get(at)); at++) {
				if (code.get(at).is(name) && isEnd(code.get(at + 1))) {
					return i;
				}
			}
		}
		return -1;
	}

	/** @return where each part begins of what stands between a "(" and its ")" */
	private static List<Integer> parts(List<Token> code, int open) {
		var parts = new ArrayList<Integer>(List.of(open + 1));
		int end = Item.close(code, open);
		for (int i = open + 1; i < end; i++) {
			if (code.get(i).is("(") || code.get(i).is("[")) {
				i = Item.close(code, i);
			} else if (code.get(i).is(",")) {
				parts.add(i + 1);
			}
		}
		return parts;
	}

	private static boolean isEnd(Token token) {
		return token.is(",") || token.is(")");
	}
}
