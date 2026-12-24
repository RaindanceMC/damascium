package de.raindancer118.damascium.memory;

import it.unimi.dsi.fastutil.objects.Reference2ObjectArrayMap;
import java.util.Collection;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * All states of one block. They are ordered like the digits of a number: the last property changes with every state, the one
 * before each time the last starts over. So the state with another value is a fixed distance away and no table has to store it.
 */
public final class StateTable {
	private final Object[] states;
	private final Object[] properties;
	/** By property: its values in order, and how many states lie between two of them. */
	private final Object[][] values;
	private final int[] strides;

	private StateTable(Object[] states, Object[] properties, Object[][] values, int[] strides) {
		this.states = states;
		this.properties = properties;
		this.values = values;
		this.strides = strides;
	}

	/** Null if the states are not ordered as expected, because another mod builds them differently. */
	public static StateTable of(Collection<?> all, Collection<Reference2ObjectArrayMap<Property<?>, Comparable<?>>> valuesByState) {
		var states = all.toArray();
		var first = valuesByState.iterator().next();
		var properties = first.keySet().toArray();
		var values = new Object[properties.length][];
		var strides = new int[properties.length];
		int stride = 1;
		for (int i = properties.length - 1; i >= 0; i--) {
			values[i] = ((Property<?>) properties[i]).getPossibleValues().toArray();
			strides[i] = stride;
			stride *= values[i].length;
		}
		if (stride != states.length || states.length != valuesByState.size()) {
			return null;
		}
		var made = new StateTable(states, properties, values, strides);
		int index = 0;
		for (var expected : valuesByState) {
			if (!made.isAt(index++, expected)) {
				return null;
			}
		}
		return made;
	}

	private boolean isAt(int index, Reference2ObjectArrayMap<Property<?>, Comparable<?>> expected) {
		if (expected.size() != properties.length) {
			return false;
		}
		for (int i = 0; i < properties.length; i++) {
			if (!values[i][index / strides[i] % values[i].length].equals(expected.get(properties[i]))) {
				return false;
			}
		}
		return true;
	}

	/** The state that differs from the one at this index only in this property, null if it has no such property or value. */
	public Object with(int index, Object property, Object value) {
		for (int i = 0; i < properties.length; i++) {
			if (properties[i] == property) {
				var possible = values[i];
				for (int to = 0; to < possible.length; to++) {
					if (possible[to] == value || possible[to].equals(value)) {
						return states[index + (to - index / strides[i] % possible.length) * strides[i]];
					}
				}
				return null;
			}
		}
		return null;
	}

	/** The same values in the same order, without a list of the properties of its own. */
	public Reference2ObjectArrayMap<Property<?>, Comparable<?>> slim(Reference2ObjectArrayMap<Property<?>, Comparable<?>> own) {
		return new Reference2ObjectArrayMap<>(properties, own.values().toArray(), properties.length);
	}
}
