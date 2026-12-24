package de.raindancer118.damascium.mixin.start;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.font.GlyphProvider;
import de.raindancer118.damascium.start.FontSelection;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.gui.font.FontOption;
import net.minecraft.client.gui.font.FontSet;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Takes over what {@link FontSelection} has prepared, so the render thread does not go through all letters. */
@Mixin(FontSet.class)
abstract class FontSetMixin implements FontSelection.Selector {
	@Shadow
	@Final
	private Int2ObjectMap<IntList> glyphsByWidth;

	@Shadow
	private List<GlyphProvider> selectProviders(List<GlyphProvider.Conditional> all, Set<FontOption> options) {
		throw new AssertionError();
	}

	@Override
	public FontSelection damascium$select(List<GlyphProvider.Conditional> all, Set<FontOption> options) {
		return new FontSelection(Set.copyOf(options), selectProviders(all, options), glyphsByWidth);
	}

	@WrapMethod(method = "selectProviders")
	private List<GlyphProvider> damascium$useReady(List<GlyphProvider.Conditional> all, Set<FontOption> options,
			Operation<List<GlyphProvider>> original) {
		var ready = FontSelection.take(all, options);
		if (ready == null) {
			return original.call(all, options);
		}
		glyphsByWidth.putAll(ready.byWidth());
		return ready.active();
	}
}
