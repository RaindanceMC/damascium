package de.raindancer118.damascium.start;

import com.mojang.blaze3d.font.GlyphProvider;
import com.mojang.blaze3d.font.SpaceProvider;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.gui.font.AllMissingGlyphProvider;
import net.minecraft.client.gui.font.FontOption;
import net.minecraft.client.gui.font.providers.BitmapProvider;
import net.minecraft.client.gui.font.providers.UnihexProvider;

/**
 * Which providers a font really uses, and which letters are equally wide. Minecraft goes through 100,000 letters per font to find out, on
 * the render thread. Here the threads that load the fonts do it, and the render thread only takes the result. Theorem 3 of
 * docs/proof/start.md.
 *
 * @param options for which this was selected
 * @param active the providers with at least one letter that no other one before them has
 */
public record FontSelection(Set<FontOption> options, List<GlyphProvider> active, Int2ObjectMap<IntList> byWidth) {
	/** Something that can select without having done so before. Implemented by {@code FontSet}. */
	public interface Selector {
		FontSelection damascium$select(List<GlyphProvider.Conditional> all, Set<FontOption> options);
	}

	/** Providers that only look something up, so several threads can ask them at once. */
	private static final Set<Class<?>> TABLE_TYPES = Set.of(BitmapProvider.class, SpaceProvider.class, UnihexProvider.class,
			AllMissingGlyphProvider.class);
	/** By the providers to select from. Two such lists are only equal if they have the same objects. */
	private static final Map<List<GlyphProvider.Conditional>, FontSelection> READY = new ConcurrentHashMap<>();

	public static boolean areTables(List<GlyphProvider.Conditional> providers) {
		return providers.stream().allMatch(each -> TABLE_TYPES.contains(each.provider().getClass()));
	}

	/** Selects now what {@link #take} will be asked for later. */
	public static void prepare(Selector selector, List<GlyphProvider.Conditional> all, Set<FontOption> options) {
		if (areTables(all)) {
			READY.put(List.copyOf(all), selector.damascium$select(all, options));
		}
	}

	/** @return null if nothing was prepared for these providers and options */
	public static FontSelection take(List<GlyphProvider.Conditional> all, Set<FontOption> options) {
		var ready = READY.isEmpty() ? null : READY.get(all);
		return ready != null && ready.options.equals(options) ? ready : null;
	}

	public static void clear() {
		READY.clear();
	}
}
