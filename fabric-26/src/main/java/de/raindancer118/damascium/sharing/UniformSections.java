package de.raindancer118.damascium.sharing;

import com.google.common.collect.MapMaker;
import java.util.List;
import java.util.concurrent.ConcurrentMap;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.SingleValuePalette;

/**
 * Keeps the data of sections that consist of a single kind of block, or of a single biome, only once per kind. Most sections of a world are
 * nothing but air or stone, and nearly all have one biome. Theorem 6 of docs/proof/sharing.md.
 */
public final class UniformSections {
	/** By what they consist of, for as long as any section does. */
	private static final ConcurrentMap<Object, PalettedContainer.Data<?>> ALL = new MapMaker().weakKeys().weakValues().makeMap();

	private UniformSections() {}

	/** Minecraft's copy keeps a palette with a single value, although reading from a packet changes it. */
	public static <T> PalettedContainer.Data<T> copy(PalettedContainer.Data<T> data) {
		return data.palette() instanceof SingleValuePalette<T> palette && palette.value != null
				? new PalettedContainer.Data<>(data.configuration(), data.storage().copy(),
						new SingleValuePalette<>(List.of(palette.value)))
				: data.copy();
	}

	/**
	 * Numbers are up to the container here, not to its palette, so that only the size matters.
	 *
	 * @return what everybody has who has the same, or null if there is more than one thing in it
	 */
	@SuppressWarnings("unchecked")
	public static <T> PalettedContainer.Data<T> of(PalettedContainer.Data<T> data) {
		if (data.storage().getBits() != 0 || !(data.palette() instanceof SingleValuePalette<T> palette) || palette.value == null) {
			return null;
		}
		var known = (PalettedContainer.Data<T>) ALL.get(palette.value);
		if (known == null) {
			var faster = (PalettedContainer.Data<T>) ALL.putIfAbsent(palette.value, data);
			known = faster == null ? data : faster;
		}
		return known.storage().getSize() == data.storage().getSize() && known.configuration().equals(data.configuration()) ? known : null;
	}
}
