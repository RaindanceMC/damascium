package de.raindancer118.damascium.duel.mixin;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.font.FontManager;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** What the fonts have made of the resource packs. */
public final class FontAccess {
	private FontAccess() {
	}

	@Mixin(Minecraft.class)
	public interface Game {
		@Accessor
		FontManager getFontManager();
	}

	@Mixin(FontManager.class)
	public interface Manager {
		@Accessor
		Map<ResourceLocation, FontSet> getFontSets();
	}

	@Mixin(FontSet.class)
	public interface OneFont {
		@Accessor
		Int2ObjectMap<IntList> getGlyphsByWidth();
	}
}
