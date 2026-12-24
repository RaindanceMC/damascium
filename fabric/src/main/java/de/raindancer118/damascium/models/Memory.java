package de.raindancer118.damascium.models;

import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;

/** What an entity remembers from one frame to the next: the variables var and varb of its models. */
public final class Memory {
	/** An entity */
	public interface Holder {
		Memory damascium$memory();

		void damascium$remember(Memory memory);
	}

	/** Moves on when resource packs are loaded, the variables have other numbers then. */
	static int generation;

	final double[] values;
	/** Where the entity was when it was first drawn. Models that depend on that stay the same when it walks away. */
	final BlockPos met;
	int anger;
	/** Which model this one has, and which rule said so */
	int model;
	int rule;
	/** When that has to be asked again, in ticks of the entity */
	int next;
	private final int madeIn = generation;

	Memory(Slots slots, BlockPos met) {
		values = Arrays.copyOf(slots.first, slots.count());
		this.met = met;
	}

	static Memory of(Entity entity, Slots slots) {
		var holder = (Holder) entity;
		var memory = holder.damascium$memory();
		if (memory == null || memory.madeIn != generation) {
			memory = new Memory(slots, entity.blockPosition());
			holder.damascium$remember(memory);
		}
		return memory;
	}
}
