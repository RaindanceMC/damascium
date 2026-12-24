package de.raindancer118.damascium.sharing;

import com.google.common.collect.MapMaker;
import java.util.List;
import java.util.concurrent.ConcurrentMap;
import net.minecraft.core.IdMap;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.SingleValuePalette;

/**
 * Keeps the data of sections that consist of a single kind of block, or of a single biome, only once per kind. Most sections of a world are
 * nothing but air or stone, and nearly all have one biome. Theorem 6 of docs/proof/sharing.md.
 */
public final class UniformSections {
	/** A palette that belongs to no container, so it can never grow. */
	private static final class UniformPalette<T> extends SingleValuePalette<T> {
		private final T value;
		private final int id;

		UniformPalette(IdMap<T> ids, T value) {
			super(ids, null, List.of(value));
			this.value = value;
			id = ids.getId(value);
		}

		@Override
		public int idFor(T wanted) {
			if (wanted != value) {
				throw new IllegalStateException(
						"Somebody writes into a section without Damascium noticing. Please report it, and switch off Damascium's memory option");
			}
			return 0;
		}
	}

	/** For each kind of block and each biome, as long as there is a section with it. */
	private static final ConcurrentMap<Object, PalettedContainer.Data<?>> BY_VALUE = new MapMaker().weakKeys().weakValues().makeMap();

	private UniformSections() {}

	/** @return the data for all containers with the same value everywhere, or null if these have several values */
	@SuppressWarnings("unchecked")
	public static <T> PalettedContainer.Data<T> of(PalettedContainer.Data<T> data, IdMap<T> ids) {
		if (data.storage().getBits() != 0 || !(data.palette() instanceof SingleValuePalette<T> palette)) {
			return null;
		}
		var value = palette.valueFor(0);
		var known = (PalettedContainer.Data<T>) BY_VALUE.get(value);
		if (known == null) {
			known = new PalettedContainer.Data<>(data.configuration(), data.storage(), new UniformPalette<>(ids, value));
			var faster = (PalettedContainer.Data<T>) BY_VALUE.putIfAbsent(value, known);
			known = faster == null ? known : faster;
		}
		return known == data || isInterchangeable(known, data, ids.getId(value)) ? known : null;
	}

	/** @param id of the value in the list that {@code data} is from. Another list may number it differently. */
	private static <T> boolean isInterchangeable(PalettedContainer.Data<T> known, PalettedContainer.Data<T> data, int id) {
		return ((UniformPalette<T>) known.palette()).id == id && known.storage().getSize() == data.storage().getSize()
				&& known.configuration().equals(data.configuration());
	}
}
