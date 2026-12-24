package de.raindancer118.damascium.sharing;

import com.google.common.collect.MapMaker;
import java.util.List;
import java.util.concurrent.ConcurrentMap;
import net.minecraft.core.IdMap;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.SingleValuePalette;

/**
 * Most sections of a world are nothing but air or stone, and nearly all have one biome. Those with the same one share all there is
 * to know about it. See docs/proof/sharing.md, theorem 6.
 */
public final class UniformSections {
	private static final class One<T> extends SingleValuePalette<T> {
		private final T value;
		private final int id;

		One(IdMap<T> ids, T value) {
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

	/** By what they consist of, for as long as any section does. */
	private static final ConcurrentMap<Object, PalettedContainer.Data<?>> ALL = new MapMaker().weakKeys().weakValues().makeMap();

	private UniformSections() {}

	/** @return what everybody has who has the same, or null if there is more than one thing in it */
	@SuppressWarnings("unchecked")
	public static <T> PalettedContainer.Data<T> of(PalettedContainer.Data<T> data, IdMap<T> ids) {
		if (data.storage().getBits() != 0 || !(data.palette() instanceof SingleValuePalette<T> palette)) {
			return null;
		}
		var value = palette.valueFor(0);
		var known = (PalettedContainer.Data<T>) ALL.get(value);
		if (known == null) {
			known = new PalettedContainer.Data<>(data.configuration(), data.storage(), new One<>(ids, value));
			var faster = (PalettedContainer.Data<T>) ALL.putIfAbsent(value, known);
			known = faster == null ? known : faster;
		}
		boolean fits = known == data
				|| ((One<T>) known.palette()).id == ids.getId(value) && known.storage().getSize() == data.storage().getSize()
						&& known.configuration().equals(data.configuration());
		return fits ? known : null;
	}
}
