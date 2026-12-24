package de.raindancer118.damascium.memory;

import it.unimi.dsi.fastutil.objects.Reference2ObjectArrayMap;
import java.util.Collection;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * All states of one block. They are ordered like the digits of a number: the last property changes with every state, and each other one
 * whenever those after it start over. So the state with another value is a fixed distance away, and no state needs a table of its
 * neighbours.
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

	/** @return null if the states are not ordered as expected, because another mod builds them differently */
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
		var table = new StateTable(states, properties, values, strides);
		int index = 0;
		for (var expected : valuesByState) {
			if (!table.matches(index++, expected)) {
				return null;
			}
		}
		return table;
	}

	private boolean matches(int index, Reference2ObjectArrayMap<Property<?>, Comparable<?>> expected) {
		if (expected.size() != properties.length) {
			return false;
		}
		for (int i = 0; i < properties.length; i++) {
			if (!values[i][valueIndex(index, i)].equals(expected.get(properties[i]))) {
				return false;
			}
		}
		return true;
	}

	/** @return which value of the property the state at this index has */
	private int valueIndex(int index, int property) {
		return index / strides[property] % values[property].length;
	}

	/** @return the state that differs from the one at this index only in this property, or null if there is no such property or value */
	public Object withValue(int index, Object property, Object value) {
		for (int i = 0; i < properties.length; i++) {
			if (properties[i] == property) {
				int wanted = indexOf(values[i], value);
				return wanted < 0 ? null : states[index + (wanted - valueIndex(index, i)) * strides[i]];
			}
		}
		return null;
	}

	private static int indexOf(Object[] values, Object value) {
		for (int i = 0; i < values.length; i++) {
			if (values[i] == value || values[i].equals(value)) {
				return i;
			}
		}
		return -1;
	}

	/** @return the same values in the same order, but with the list of properties that all states share */
	public Reference2ObjectArrayMap<Property<?>, Comparable<?>> shareProperties(Reference2ObjectArrayMap<Property<?>, Comparable<?>> own) {
		return new Reference2ObjectArrayMap<>(properties, own.values().toArray(), properties.length);
	}
}
