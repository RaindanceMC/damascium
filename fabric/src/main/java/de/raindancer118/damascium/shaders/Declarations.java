package de.raindancer118.damascium.shaders;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Everything that is declared in one stage, and what of it the translation needs. An item is only written down once something that is
 * needed itself uses its name, so a program does not carry the functions and uniforms of a whole pack along.
 */
final class Declarations {
	private final List<Item> items = new ArrayList<>();
	/** The items as they are written down, null for what nobody needs. */
	private final List<Item> needed = new ArrayList<>();
	private final Map<String, List<Integer>> byName = new HashMap<>();
	private final Set<String> constants = new HashSet<>();
	/** Needed ones that nobody has looked into yet. */
	private final Deque<Integer> unread = new ArrayDeque<>();
	private final List<Integer> attributes = new ArrayList<>();
	private int packStart;
	private int packEnd;

	/** @return its index */
	int add(Item item) {
		String name = item.name();
		int index = items.size();
		items.add(item);
		needed.add(null);
		if (name != null) {
			register(name, index);
		}
		if (item.kind() == Item.Kind.BLOCK) {
			register(item.typeName(), index);
			if (name == null) {
				registerMembers(item.type(), index);
			}
		}
		if (item.kind() == Item.Kind.VARIABLE && item.storage().equals("const")) {
			constants.add(name);
		}
		return index;
	}

	/** For attributes that became variables. They have to be read again each time that the main() of the pack runs. */
	int addAttribute(Item item) {
		int index = add(item);
		attributes.add(index);
		return index;
	}

	private void register(String name, int index) {
		byName.computeIfAbsent(name, any -> new ArrayList<>(1)).add(index);
	}

	/** Without a name for the block, what is in it can be used like any other variable. */
	private void registerMembers(List<Token> block, int index) {
		for (int i = 2; i + 1 < block.size(); i++) {
			var next = block.get(i + 1);
			if (block.get(i).isName() && (next.is(";") || next.is(",") || next.is("["))) {
				register(block.get(i).text(), index);
			}
		}
	}

	/** The declarations of the pack come next. What is added behind {@link #endPack} belongs in front of them. */
	void beginPack() {
		packStart = items.size();
	}

	void endPack() {
		packEnd = items.size();
	}

	boolean isKnown(String name) {
		return byName.containsKey(name);
	}

	boolean isVariable(String name) {
		var known = byName.get(name);
		return known != null && items.get(known.getFirst()).kind() == Item.Kind.VARIABLE;
	}

	/** Whether it is a "const" of the whole stage. */
	boolean isConstant(String name) {
		return constants.contains(name);
	}

	boolean isNeeded(int index) {
		return needed.get(index) != null;
	}

	boolean isNeeded(String name) {
		var known = byName.get(name);
		return known != null && isNeeded(known.getFirst());
	}

	/** @return false if there is nothing with this name */
	boolean need(String name) {
		var known = byName.get(name);
		if (known == null) {
			return false;
		}
		for (int index : known) {
			need(index);
		}
		return true;
	}

	void need(int index) {
		if (!isNeeded(index)) {
			needed.set(index, items.get(index));
			unread.add(index);
		}
	}

	/** Needs what runs or counts without being named anywhere, like "layout(triangles) in;". */
	void needUnnamed() {
		for (int i = 0; i < items.size(); i++) {
			var item = items.get(i);
			if (item.kind() == Item.Kind.OTHER || item.kind() == Item.Kind.BLOCK && item.storage().equals("out")) {
				need(i);
			}
		}
	}

	/** @return the index of an item that is needed but was not looked into yet, or null */
	Integer nextUnread() {
		return unread.poll();
	}

	Item get(int index) {
		return items.get(index);
	}

	/** Writes down another item than the declared one. */
	void replace(int index, Item item) {
		needed.set(index, item);
	}

	/** In the order in which they were added. */
	List<Item> needed() {
		return needed.stream().filter(Objects::nonNull).toList();
	}

	/** In the order in which they can be written down. */
	List<Item> neededInOrder() {
		var ordered = new ArrayList<>(needed.subList(0, packStart));
		ordered.addAll(needed.subList(packEnd, needed.size()));
		ordered.addAll(needed.subList(packStart, packEnd));
		ordered.removeIf(Objects::isNull);
		return ordered;
	}

	/** See {@link #addAttribute}. */
	List<Item> neededAttributes() {
		return attributes.stream().map(needed::get).filter(Objects::nonNull).toList();
	}
}
