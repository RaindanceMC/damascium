package de.raindancer118.damascium.world;

import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * Which sections of a chunk have blocks that random ticks may do something with, so nobody has to ask all of them. See docs/proof/world.md,
 * theorem 26.
 */
public final class RandomTickSections {
	/** After so many ticks all are asked again, in case somebody has changed one without telling. */
	static final int TRUST = 64;

	public interface Chunk {
		/** @return null if every section has to be asked */
		RandomTickSections damascium$restless();
	}

	public interface Section {
		void damascium$isIn(RandomTickSections chunk);
	}

	private final LevelChunkSection[] sections;
	/** One bit for each section. */
	private long bits;
	/** Ticks until the bits are too old. */
	private int left;

	public RandomTickSections(LevelChunkSection[] sections) {
		this.sections = sections;
		for (var section : sections) {
			if ((Object) section instanceof Section one) {
				one.damascium$isIn(this);
			}
		}
	}

	public static boolean fits(LevelChunkSection[] sections) {
		return sections.length <= Long.SIZE;
	}

	/** One of the sections may answer differently from now on. */
	public void change() {
		left = 0;
	}

	/** Minecraft begins with the lowest section in every tick. */
	public boolean has(int section) {
		if (section == 0) {
			left--;
		}
		return (bits() >> section & 1) != 0;
	}

	long bits() {
		if (left <= 0) {
			long found = 0;
			for (int i = 0; i < sections.length; i++) {
				found |= sections[i].isRandomlyTicking() ? 1L << i : 0;
			}
			bits = found;
			left = TRUST;
		}
		return bits;
	}
}
