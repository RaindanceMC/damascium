package de.raindancer118.damascium.sharing;

import net.minecraft.world.level.chunk.PalettedContainer;

/**
 * A container of blocks or biomes whose data may belong to other containers as well, until one of them writes and makes its own copy first.
 * Implemented by {@code PalettedContainer}. Theorem 1 of docs/proof/sharing.md.
 */
public interface SharedContainer<T> {
	/** @return the data, which this container will never write into from now on */
	PalettedContainer.Data<T> damascium$share();

	/**
	 * Uses the data of another container. Only for the thread that writes into this one.
	 *
	 * @param shared equal to the own data, and already returned by {@link #damascium$share} of the other container
	 */
	void damascium$adopt(PalettedContainer.Data<T> shared);

	/** Makes sure that nobody else has the data. Has to be called before writing into them past {@link PalettedContainer#set}. */
	void damascium$ensureOwned();
}
