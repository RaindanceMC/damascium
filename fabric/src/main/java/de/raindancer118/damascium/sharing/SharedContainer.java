package de.raindancer118.damascium.sharing;

import java.util.ArrayList;
import net.minecraft.core.IdMap;
import net.minecraft.world.level.chunk.GlobalPalette;
import net.minecraft.world.level.chunk.PaletteResize;
import net.minecraft.world.level.chunk.PalettedContainer;

/** A container whose blocks may belong to others as well, until one of them writes. See docs/proof/sharing.md, theorem 1. */
public interface SharedContainer<T> {
	/** Notes that somebody else has the blocks from now on. */
	PalettedContainer.Data<T> damascium$share();

	/**
	 * Only for whoever writes into it.
	 *
	 * @param shared equal to what it has, and noted by somebody else already
	 */
	void damascium$take(PalettedContainer.Data<T> shared);

	/** For whoever is about to write past {@link PalettedContainer#set}. */
	void damascium$own();

	static void own(PalettedContainer<?> container) {
		if (container instanceof SharedContainer<?> shared) {
			shared.damascium$own();
		}
	}

	/** @param owner who will be asked for more room */
	static <T> PalettedContainer.Data<T> copy(PalettedContainer.Data<T> data, IdMap<T> ids, PaletteResize<T> owner) {
		var palette = data.palette();
		if (!(palette instanceof GlobalPalette)) {
			var things = new ArrayList<T>(palette.getSize());
			for (int i = 0; i < palette.getSize(); i++) {
				things.add(palette.valueFor(i));
			}
			palette = data.configuration().factory().create(data.configuration().bits(), ids, owner, things);
		}
		return new PalettedContainer.Data<>(data.configuration(), data.storage().copy(), palette);
	}
}
