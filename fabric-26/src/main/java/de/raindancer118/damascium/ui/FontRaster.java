package de.raindancer118.damascium.ui;

import com.mojang.blaze3d.font.GlyphProvider;
import com.mojang.blaze3d.font.TrueTypeGlyphProvider;
import it.unimi.dsi.fastutil.ints.IntSet;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GlyphSource;
import net.minecraft.client.gui.font.FontOption;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.client.gui.font.GlyphStitcher;
import net.minecraft.client.gui.font.glyphs.EffectGlyph;
import net.minecraft.client.gui.font.providers.FreeTypeUtil;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.freetype.FT_Face;
import org.lwjgl.util.freetype.FreeType;

/**
 * Fonts rasterised for exactly the size they appear in, so that no letter is ever scaled. Works before Minecraft has loaded any resources,
 * which the loading screen needs.
 */
enum FontRaster {
	TEXT, STRONG, ICONS;

	private static final Map<Key, Cut> CUTS = new HashMap<>();
	private static float currentUnit;
	/** Minecraft wants a name of its own for every texture. */
	private static int nextName;

	/** What a {@link Cut} is made for, besides the unit. */
	private record Key(FontRaster type, float size) {}

	/**
	 * A font in one size.
	 *
	 * @param known characters. Whatever else a text has, Minecraft's own font has to draw it
	 */
	record Cut(Font font, FontSet set, GlyphProvider glyphs, IntSet known) {
		boolean covers(String text) {
			return text.codePoints().allMatch(known::contains);
		}

		private void close() {
			set.close();
			glyphs.close();
		}
	}

	/** Has the same letters for every name of a font. */
	private record Only(FontSet set) implements Font.Provider {
		@Override
		public GlyphSource glyphs(FontDescription name) {
			return set.source(false);
		}

		@Override
		public EffectGlyph effect() {
			return set.whiteGlyph();
		}
	}

	/**
	 * @param size in units of the {@link Canvas}
	 * @param unit pixels per unit. If it has changed, nobody needs the sizes from before
	 */
	Cut cutFor(float size, float unit) {
		if (unit != currentUnit) {
			CUTS.values().forEach(Cut::close);
			CUTS.clear();
			currentUnit = unit;
		}
		return CUTS.computeIfAbsent(new Key(this, size), key -> createCut(size, unit));
	}

	private Cut createCut(float size, float unit) {
		var glyphs = load(size, unit);
		var set = new FontSet(new GlyphStitcher(Minecraft.getInstance().getTextureManager(),
				Identifier.fromNamespaceAndPath("damascium", "type/" + nextName++)));
		set.reload(List.of(new GlyphProvider.Conditional(glyphs, FontOption.Filter.ALWAYS_PASS)), Set.of());
		return new Cut(new Font(new Only(set)), set, glyphs, glyphs.getSupportedGlyphs());
	}

	private TrueTypeGlyphProvider load(float size, float unit) {
		byte[] file = readFile();
		// Freed by the provider
		var memory = MemoryUtil.memAlloc(file.length).put(file).flip();
		synchronized (FreeTypeUtil.LIBRARY_LOCK) {
			try (var stack = MemoryStack.stackPush()) {
				var pointer = stack.mallocPointer(1);
				FreeTypeUtil.assertError(FreeType.FT_New_Memory_Face(FreeTypeUtil.getLibrary(), memory, 0L, pointer),
						"Loading the interface font");
				var face = FT_Face.create(pointer.get());
				FreeTypeUtil.assertError(FreeType.FT_Select_Charmap(face, FreeType.FT_ENCODING_UNICODE), "Finding its characters");
				return new TrueTypeGlyphProvider(memory, face, size, unit, 0, 0, "");
			}
		}
	}

	private byte[] readFile() {
		var path = "/assets/damascium/ui/" + name().toLowerCase(Locale.ROOT) + ".ttf";
		try (var stream = FontRaster.class.getResourceAsStream(path)) {
			return stream.readAllBytes();
		} catch (IOException failure) {
			throw new IllegalStateException(failure);
		}
	}
}
