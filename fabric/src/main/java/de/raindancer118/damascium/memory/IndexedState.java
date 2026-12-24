package de.raindancer118.damascium.memory;

import it.unimi.dsi.fastutil.objects.Reference2ObjectArrayMap;
import net.minecraft.world.level.block.state.properties.Property;

/** A state that knows its place among the others of its block. */
public interface IndexedState {
	Reference2ObjectArrayMap<Property<?>, Comparable<?>> damascium$values();

	void damascium$join(StateTable states, int index);
}
