package de.raindancer118.damascium.models;

import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;

/** What an entity remembers from one frame to the next: the variables var and varb of its models. */
public final class Memory {
	/** An entity, which keeps this for us. */
	public interface Holder {
		Memory damascium$memory();

		void damascium$remember(Memory memory);
	}

	/** Moves on when resource packs are loaded, the variables have other numbers then. */
	static int generation;

	final double[] values;
	/** Where the entity was when it was first drawn. Models that depend on that stay the same when it walks away. */
	final BlockPos met;
	/** The highest anger since it was last calm, in ticks. */
	int anger;
	/** The number of the model that this one has, 0 before it was chosen, and of the rule that said so. */
	int model;
	int rule;
	/** When that has to be chosen again, in ticks of the entity. */
	int nextChoice;
	private final int madeIn = generation;

	Memory(Slots slots, BlockPos met) {
		values = Arrays.copyOf(slots.first, slots.count());
		this.met = met;
	}

	/** @param slots of all variables that models remember, for an entity that has none yet */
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
