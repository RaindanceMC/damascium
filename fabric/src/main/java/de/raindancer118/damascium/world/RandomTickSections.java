package de.raindancer118.damascium.world;

import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * Remembers which sections of a chunk have blocks that react to random ticks. Minecraft asks all 24 sections in every tick, each of them
 * somewhere else in memory, and few have such blocks. Theorem 26 of docs/proof/world.md.
 */
public final class RandomTickSections {
	/** After so many ticks all sections are asked again, in case another mod has changed one without telling. */
	static final int MAX_AGE_TICKS = 64;

	/** Implemented by {@code LevelChunk}. */
	public interface Chunk {
		/** @return null if every section has to be asked */
		RandomTickSections damascium$randomTickSections();
	}

	/** Implemented by {@code LevelChunkSection}. */
	public interface Section {
		/** @param owner has to be {@link #invalidate invalidated} whenever the counts of this section change */
		void damascium$setOwner(RandomTickSections owner);
	}

	private final LevelChunkSection[] sections;
	/** One bit for each section. */
	private long bits;
	/** How long the bits are still good for. */
	private int ticksLeft;

	public RandomTickSections(LevelChunkSection[] sections) {
		this.sections = sections;
		for (var section : sections) {
			if ((Object) section instanceof Section member) {
				member.damascium$setOwner(this);
			}
		}
	}

	public static boolean fits(LevelChunkSection[] sections) {
		return sections.length <= Long.SIZE;
	}

	/** One of the sections may answer differently from now on. */
	public void invalidate() {
		ticksLeft = 0;
	}

	/** Has to be asked for section zero first in every tick, as Minecraft does. That is how the ticks are counted. */
	public boolean ticksRandomly(int section) {
		if (section == 0) {
			ticksLeft--;
		}
		return (bits() >> section & 1) != 0;
	}

	long bits() {
		if (ticksLeft <= 0) {
			long ticking = 0;
			for (int i = 0; i < sections.length; i++) {
				ticking |= sections[i].isRandomlyTicking() ? 1L << i : 0;
			}
			bits = ticking;
			ticksLeft = MAX_AGE_TICKS;
		}
		return bits;
	}
}
