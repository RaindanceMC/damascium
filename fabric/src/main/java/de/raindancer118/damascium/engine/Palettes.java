package de.raindancer118.damascium.engine;

import java.util.Arrays;
import net.minecraft.util.ZeroBitStorage;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.level.chunk.PalettedContainer;

/** Reads the blocks of whole sections: every state is looked up once, not once per block. Each worker has its own. */
final class Palettes {
	/** Larger palettes are the one of the whole game, which is not worth copying. */
	private static final int LARGEST = 256;

	private final int[] ids = new int[4096];
	private final Traits[] traits = new Traits[LARGEST];
	private PalettedContainer.Data<BlockState> data;
	private Palette<BlockState> palette;
	/** How many of the traits are in use. A section of the running world may get more meanwhile. */
	private int size;
	private Traits only;

	void open(PalettedContainer<BlockState> section) {
		data = section.data;
		palette = data.palette();
		only = data.storage() instanceof ZeroBitStorage ? Traits.of(palette.valueFor(0)) : null;
		Arrays.fill(traits, 0, size, null);
		size = Math.min(LARGEST, palette.getSize());
	}

	/** @return the state all blocks have, or null */
	Traits only() {
		return only;
	}

	/** One block, for when only a few are needed. @param index x + 16 z + 256 y */
	Traits get(int index) {
		return only != null ? only : of(data.storage().get(index));
	}

	/** All blocks at once. Follow up with {@link #unpacked}. */
	void unpack() {
		if (only == null) {
			data.storage().unpack(ids);
		}
	}

	Traits unpacked(int index) {
		return only != null ? only : of(ids[index]);
	}

	private Traits of(int id) {
		if (id >= size) {
			return Traits.of(palette.valueFor(id));
		}
		var known = traits[id];
		return known != null ? known : (traits[id] = Traits.of(palette.valueFor(id)));
	}
}
