package de.raindancer118.damascium.ui;

import com.mojang.blaze3d.font.GlyphProvider;
import com.mojang.blaze3d.font.TrueTypeGlyphProvider;
import it.unimi.dsi.fastutil.ints.IntSet;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.FontOption;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.client.gui.font.providers.FreeTypeUtil;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.freetype.FT_Face;
import org.lwjgl.util.freetype.FreeType;

/** Fonts rasterised for exactly the size they appear in. Works before Minecraft has loaded any resources. */
enum FontRaster {
	TEXT, STRONG, ICONS;

	private record Key(FontRaster type, float size) {}

	/** What this font lacks, Minecraft's own one has to draw. */
	record Cut(Font font, FontSet set, GlyphProvider glyphs, IntSet known) {
		boolean covers(String text) {
			return text.codePoints().allMatch(known::contains);
		}
	}

	private static final Map<Key, Cut> CUTS = new HashMap<>();
	private static float madeFor;
	private static int names;

	Cut at(float size, float unit) {
		if (unit != madeFor) {
			CUTS.values().forEach(cut -> {
				cut.set.close();
				cut.glyphs.close();
			});
			CUTS.clear();
			madeFor = unit;
		}
		return CUTS.computeIfAbsent(new Key(this, size), key -> cut(size, unit));
	}

	private Cut cut(float size, float unit) {
		var glyphs = load(size, unit);
		var set = new FontSet(Minecraft.getInstance().getTextureManager(),
				ResourceLocation.fromNamespaceAndPath("damascium", "type/" + names++));
		set.reload(List.of(new GlyphProvider.Conditional(glyphs, FontOption.Filter.ALWAYS_PASS)), Set.of());
		return new Cut(new Font(name -> set, false), set, glyphs, glyphs.getSupportedGlyphs());
	}

	private TrueTypeGlyphProvider load(float size, float unit) {
		byte[] file;
		try (var stream = FontRaster.class
				.getResourceAsStream("/assets/damascium/ui/" + name().toLowerCase(java.util.Locale.ROOT) + ".ttf")) {
			file = stream.readAllBytes();
		} catch (IOException failure) {
			throw new IllegalStateException(failure);
		}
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
}
