package de.raindancer118.damascium.world;

import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.LegacyRandomSource;

/**
 * Draws the next place at which Minecraft lets a block give off particles or sounds, and skips those where nothing does. That are 1334
 * places around the player in every tick, and nearly all of them are air, stone or dirt. Theorem 35 of docs/proof/world.md.
 */
public final class AmbientDraws {
	/** Implemented by {@code ClientLevel}. */
	public interface Holder {
		AmbientDraws damascium$ambientDraws();
	}

	/** Finds the chunk at a position that counts in chunks. */
	public interface Chunks {
		ChunkAccess at(int x, int z);

		/** Only for versions in which nobody knows it for the whole world. The section may lie below or above it. */
		default boolean mayHaveParticles(ChunkAccess chunk, int section) {
			return false;
		}
	}

	private final Chunks chunks;
	private final int sectionOfZero;

	public AmbientDraws(LevelHeightAccessor height, Chunks chunks) {
		this.chunks = chunks;
		sectionOfZero = height.getSectionIndex(0);
	}

	/**
	 * Skips the next place near this one if nothing happens there.
	 *
	 * @param reach how far away it is at most, not included
	 * @return true if the generator has been moved past the place, false if it is where it was and Minecraft has to go on
	 */
	public boolean skip(RandomSource random, int x, int y, int z, int reach) {
		if (random.getClass() != LegacyRandomSource.class) {
			return false;
		}
		var generator = (LegacyRandomSource) random;
		long before = generator.seed.get();
		var numbers = new LegacyRandom(before);
		int drawnX = x + numbers.nextInt(reach) - numbers.nextInt(reach);
		int drawnY = y + numbers.nextInt(reach) - numbers.nextInt(reach);
		int drawnZ = z + numbers.nextInt(reach) - numbers.nextInt(reach);
		if (mayStir(drawnX, drawnY, drawnZ)) {
			return false;
		}
		LegacyRandom.advance(generator, before, numbers.state);
		return true;
	}

	private boolean mayStir(int x, int y, int z) {
		int index = (y >> 4) + sectionOfZero;
		var chunk = chunks.at(x >> 4, z >> 4);
		var sections = chunk.getSections();
		// Outside of the world there is only air
		return index >= 0 && index < sections.length && BlockKinds.mayStir(sections[index], x & 15, y & 15, z & 15)
				|| chunks.mayHaveParticles(chunk, index);
	}
}
