package de.raindancer118.damascium.models;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;

/** What an entity remembers from one frame to the next: the variables var and varb of its models, and what they changed around it. */
public final class Memory {
	/** An entity, which keeps this for us. */
	public interface Holder {
		Memory damascium$memory();

		void damascium$remember(Memory memory);
	}

	/** What a model found when it was moved for the first time in a frame. */
	private static final class Beginning {
		private final Rig rig;
		private final double[] values;
		private int frame = -1;

		private Beginning(Rig rig) {
			this.rig = rig;
			values = new double[rig.slots().length];
		}
	}

	/** Moves on when resource packs are loaded, the variables have other numbers then. */
	static volatile int generation;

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
	/** What the pack changed around the entity the last time, by {@link EntityOffsets}. */
	final double[] around = new double[EntityOffsets.values().length];
	/** The model that said something about {@link #around}, or null. */
	Rig changesAround;
	/** The shadow that Minecraft has for the entity, and the one it had when {@link #around} was made, in blocks. */
	float usualShadow;
	float shadowBefore;
	float usualOpacity = 1;
	/** The frame that {@link #around} is from. */
	int frame = -1;
	private final List<Beginning> beginnings = new ArrayList<>(2);
	private final int madeIn = generation;

	Memory(Slots slots, BlockPos met) {
		values = Arrays.copyOf(slots.first, slots.count());
		this.met = met;
	}

	/** @param slots of all variables that models remember, for an entity that has none yet */
	static Memory of(Entity entity, Slots slots) {
		var memory = known(entity);
		if (memory == null) {
			memory = new Memory(slots, entity.blockPosition());
			((Holder) entity).damascium$remember(memory);
		}
		return memory;
	}

	/** @return null for an entity that nobody has drawn yet */
	static Memory known(Entity entity) {
		var memory = ((Holder) entity).damascium$memory();
		return memory == null || memory.madeIn != generation ? null : memory;
	}

	/**
	 * Minecraft moves a model again for each layer on it, but a frame counts only once.
	 *
	 * @return the variables as they were before the model was moved for the first time in this frame, or null if this is that time
	 */
	double[] beginning(Rig rig, int frame) {
		Beginning own = null;
		for (int i = 0; i < beginnings.size() && own == null; i++) {
			own = beginnings.get(i).rig == rig ? beginnings.get(i) : null;
		}
		if (own == null) {
			own = new Beginning(rig);
			beginnings.add(own);
		}
		if (own.frame == frame) {
			return own.values;
		}
		own.frame = frame;
		var slots = rig.slots();
		for (int i = 0; i < slots.length; i++) {
			own.values[i] = values[slots[i]];
		}
		return null;
	}
}
