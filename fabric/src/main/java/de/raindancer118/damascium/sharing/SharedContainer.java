package de.raindancer118.damascium.sharing;

import java.util.ArrayList;
import net.minecraft.core.IdMap;
import net.minecraft.world.level.chunk.GlobalPalette;
import net.minecraft.world.level.chunk.PaletteResize;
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

	/** The same, also if sharing is off. */
	static void ensureOwned(PalettedContainer<?> container) {
		if (container instanceof SharedContainer<?> shared) {
			shared.damascium$ensureOwned();
		}
	}

	/** @param owner is asked for a larger palette when the one of the copy is full */
	static <T> PalettedContainer.Data<T> copy(PalettedContainer.Data<T> data, IdMap<T> ids, PaletteResize<T> owner) {
		var palette = data.palette();
		if (!(palette instanceof GlobalPalette)) {
			var values = new ArrayList<T>(palette.getSize());
			for (int i = 0; i < palette.getSize(); i++) {
				values.add(palette.valueFor(i));
			}
			palette = data.configuration().factory().create(data.configuration().bits(), ids, owner, values);
		}
		return new PalettedContainer.Data<>(data.configuration(), data.storage().copy(), palette);
	}
}
