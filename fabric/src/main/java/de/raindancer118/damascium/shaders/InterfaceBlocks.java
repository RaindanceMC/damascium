package de.raindancer118.damascium.shaders;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Takes blocks like "out Data { vec4 color; } result;" apart, so that both stages hand on single variables. The name of the block goes into
 * the names of its variables, because each stage may call the block itself as it likes.
 */
final class InterfaceBlocks {
	private final List<Item> items;
	/** By the name that this stage gives the block. */
	private final Map<String, Item> blocks = new HashMap<>();
	/** Which variables this stage does something with, the rest is left out. */
	private final Set<String> used = new HashSet<>();

	private InterfaceBlocks(List<Item> items) {
		this.items = items;
		items.stream().filter(InterfaceBlocks::isSimple).forEach(block -> blocks.put(block.name(), block));
		items.forEach(item -> parts(item).forEach(this::keepOther));
	}

	/** @return the same without blocks, except for those that are more than a few variables */
	static List<Item> takeApart(List<Item> items) {
		var parts = new InterfaceBlocks(items);
		return parts.blocks.isEmpty() ? items : parts.takeApart();
	}

	private static boolean isSimple(Item item) {
		boolean isHandedOn = item.storage().equals("in") || item.storage().equals("out");
		return item.kind() == Item.Kind.BLOCK && isHandedOn && item.name() != null && item.rest().isEmpty()
				&& !item.typeName().startsWith("gl_");
	}

	private static Stream<List<Token>> parts(Item item) {
		return Stream.of(item.type(), item.rest());
	}

	/** Without a dot behind it the name belongs to something else as well, e.g. to a parameter. */
	private void keepOther(List<Token> tokens) {
		for (int i = 0; i < tokens.size(); i++) {
			if (blocks.containsKey(tokens.get(i).text()) && !isBehindDot(tokens, i) && !isDot(tokens, i + 1)) {
				blocks.remove(tokens.get(i).text());
			}
		}
	}

	private static boolean isBehindDot(List<Token> tokens, int at) {
		return isDot(tokens, at - 1);
	}

	private static boolean isDot(List<Token> tokens, int at) {
		return at >= 0 && at < tokens.size() && tokens.get(at).is(".");
	}

	private List<Item> takeApart() {
		var renamed = items.stream()
				.map(item -> isTakenApart(item) ? item
						: new Item(item.kind(), item.qualifiers(), renamed(item.type()), item.name(), renamed(item.rest())))
				.toList();
		return renamed.stream().flatMap(item -> isTakenApart(item) ? variables(item) : Stream.of(item)).toList();
	}

	private boolean isTakenApart(Item item) {
		return item.name() != null && item == blocks.get(item.name());
	}

	private Stream<Item> variables(Item block) {
		var inside = block.type().subList(2, block.type().size() - 1);
		return Item.parse(inside, block.typeName()).stream().map(variable -> {
			var qualifiers = new ArrayList<>(block.qualifiers());
			qualifiers.addAll(variable.qualifiers());
			return new Item(variable.kind(), qualifiers, variable.type(), name(block, variable.name()), variable.rest());
		}).filter(variable -> used.contains(variable.name()));
	}

	private static String name(Item block, String variable) {
		return "damascium_" + block.typeName() + '_' + variable;
	}

	private List<Token> renamed(List<Token> tokens) {
		var renamed = new ArrayList<Token>(tokens.size());
		for (int i = 0; i < tokens.size(); i++) {
			var token = tokens.get(i);
			var block = isBehindDot(tokens, i) ? null : blocks.get(token.text());
			if (block != null) {
				i += 2;
				token = token.named(name(block, tokens.get(i).text()));
				used.add(token.text());
			}
			renamed.add(token);
		}
		return renamed;
	}
}
