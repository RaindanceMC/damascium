package de.raindancer118.damascium.shaders;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** A hash table of macros that is cheap to copy: every program starts with the same few hundred and adds its own. */
public final class Macros {
	/** Its length is a power of two, and at least half of it is empty. */
	private Macro[] slots;
	private int count;

	public Macros() {
		slots = new Macro[256];
	}

	/** Names with their values as a pack sees them, e.g. MC_VERSION to "12101" and IS_IRIS to "". */
	public Macros(Map<String, String> defines) {
		this();
		defines.forEach(this::define);
	}

	public Macros copy() {
		var copy = new Macros();
		copy.slots = slots.clone();
		copy.count = count;
		return copy;
	}

	/** With "1" instead of nothing, so that "#if IS_IRIS" is true. That is how .properties files see them. */
	Macros filled() {
		var copy = copy();
		for (int i = 0; i < slots.length; i++) {
			if (slots[i] != null && slots[i].parameters == null && slots[i].body.length == 0) {
				copy.slots[i] = new Macro(slots[i].name, null, Lexer.tokens("1"));
			}
		}
		return copy;
	}

	/** All names with their values, sorted. */
	String list() {
		return Arrays.stream(slots).filter(Objects::nonNull).map(macro -> macro.name + " " + Token.print(List.of(macro.body))).sorted()
				.collect(Collectors.joining("\n"));
	}

	public void define(String name, String value) {
		put(new Macro(name, null, Lexer.tokens(value)));
	}

	void put(Macro macro) {
		int i = find(macro.name);
		if (slots[i] == null && ++count * 2 > slots.length) {
			var old = slots;
			slots = new Macro[old.length * 2];
			for (var other : old) {
				if (other != null) {
					slots[find(other.name)] = other;
				}
			}
			i = find(macro.name);
		}
		slots[i] = macro;
	}

	void remove(String name) {
		int i = find(name);
		if (slots[i] == null) {
			return;
		}
		slots[i] = null;
		count--;
		// Whatever was pushed further by the removed one has to move up
		for (int k = i + 1 & slots.length - 1; slots[k] != null; k = k + 1 & slots.length - 1) {
			var moved = slots[k];
			slots[k] = null;
			slots[find(moved.name)] = moved;
		}
	}

	/** Or null. */
	Macro get(String name) {
		return slots[find(name)];
	}

	public boolean has(String name) {
		return get(name) != null;
	}

	/** @return where the macro is, or the empty place where it belongs */
	private int find(String name) {
		int hash = name.hashCode();
		int i = (hash ^ hash >>> 15) & slots.length - 1;
		while (slots[i] != null && !slots[i].name.equals(name)) {
			i = i + 1 & slots.length - 1;
		}
		return i;
	}
}
