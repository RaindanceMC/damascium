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
 * Which providers a font really uses, and which letters are equally wide. Minecraft goes through 100,000 letters per font for this while
 * the picture stands still. Here the threads that load the fonts do it, and the render thread takes over what is ready.
 */
public record FontSelection(Set<FontOption> options, List<GlyphProvider> active, Int2ObjectMap<IntList> byWidth) {
	/** Those that only look something up, so several threads can ask them at once. */
	private static final Set<Class<?>> TABLES = Set.of(BitmapProvider.class, SpaceProvider.class, UnihexProvider.class,
			AllMissingGlyphProvider.class);
	/** By the providers to select from, which are equal only if they are the same ones. */
	private static final Map<List<GlyphProvider.Conditional>, FontSelection> READY = new ConcurrentHashMap<>();

	/** A font set that has not selected anything yet. */
	public interface Selector {
		FontSelection damascium$select(List<GlyphProvider.Conditional> all, Set<FontOption> options);
	}

	public static boolean areTables(List<GlyphProvider.Conditional> providers) {
		return providers.stream().allMatch(each -> TABLES.contains(each.provider().getClass()));
	}

	public static void prepare(Selector selector, List<GlyphProvider.Conditional> all, Set<FontOption> options) {
		if (areTables(all)) {
			READY.put(List.copyOf(all), selector.damascium$select(all, options));
		}
	}

	/** Null if it is not ready, or not for these options. */
	public static FontSelection take(List<GlyphProvider.Conditional> all, Set<FontOption> options) {
		var ready = READY.isEmpty() ? null : READY.get(all);
		return ready != null && ready.options.equals(options) ? ready : null;
	}

	public static void forget() {
		READY.clear();
	}
}
