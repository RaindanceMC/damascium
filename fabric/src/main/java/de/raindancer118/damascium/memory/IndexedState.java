package de.raindancer118.damascium.memory;

import it.unimi.dsi.fastutil.objects.Reference2ObjectArrayMap;
import net.minecraft.world.level.block.state.properties.Property;

/** A state that knows its place in the {@link StateTable} of its block. Implemented by {@code StateHolder}. */
public interface IndexedState {
	Reference2ObjectArrayMap<Property<?>, Comparable<?>> damascium$values();

	/** @param index of this state in the table */
	void damascium$setTable(StateTable states, int index);
}
