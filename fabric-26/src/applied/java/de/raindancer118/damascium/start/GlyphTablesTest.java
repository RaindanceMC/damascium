package de.raindancer118.damascium.start;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.google.gson.JsonParser;
import com.mojang.blaze3d.font.GlyphProvider;
import com.mojang.blaze3d.font.UnbakedGlyph;
import com.mojang.serialization.JsonOps;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.minecraft.client.gui.font.AllMissingGlyphProvider;
import net.minecraft.client.gui.font.CodepointMap;
import net.minecraft.client.gui.font.FontOption;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.client.gui.font.providers.UnihexProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** The letters of the Unicode font as Minecraft gets them, and who is asked for which. */
class GlyphTablesTest {
	/** What a file with letters looks like. */
	private static byte[] text(Random random, int first) {
		var text = new StringBuilder();
		for (int letter = first; letter < 0x3000; letter += 1 + random.nextInt(3)) {
			text.append(String.format("%04X:", letter));
			for (int i = random.nextBoolean() ? 32 : 64; i > 0; i--) {
				text.append(Character.toUpperCase(Character.forDigit(random.nextInt(16), 16)));
			}
			text.append('\n');
		}
		return text.toString().getBytes(StandardCharsets.US_ASCII);
	}

	private static CodepointMap<UnihexProvider.Glyph> letters(int seed) throws Exception {
		var random = new Random(seed);
		var text = text(random, 0x20 + seed);
		var all = new CodepointMap<UnihexProvider.Glyph>(UnihexProvider.Glyph[]::new, UnihexProvider.Glyph[][]::new);
		UnihexProvider.readFromStream(new ByteArrayInputStream(text),
				(letter, lines) -> all.put(letter, new UnihexProvider.Glyph(lines, random.nextInt(4), 7 + random.nextInt(8))));
		return all;
	}

	private static GlyphProvider provider(CodepointMap<UnihexProvider.Glyph> letters) throws Exception {
		var constructor = UnihexProvider.class.getDeclaredConstructor(CodepointMap.class);
		constructor.setAccessible(true);
		return constructor.newInstance(letters);
	}

	/** Reads a font as Minecraft does with every resource pack. */
	private static GlyphProvider read(byte[] text, String widths) throws Exception {
		var definition = UnihexProvider.Definition.CODEC.codec()
				.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"hex_file\": \"some:font.zip\", \"size_overrides\": " + widths + "}"))
				.getOrThrow();
		var zip = new ByteArrayOutputStream();
		try (var file = new ZipOutputStream(zip)) {
			// Otherwise the time makes two equal ones different
			file.putNextEntry(new ZipEntry("letters.hex").setLastModifiedTime(FileTime.fromMillis(0)));
			file.write(text);
		}
		var load = UnihexProvider.Definition.class.getDeclaredMethod("loadData", InputStream.class);
		load.setAccessible(true);
		return (GlyphProvider) load.invoke(definition, new ByteArrayInputStream(zip.toByteArray()));
	}

	@Test
	void sameFileSameTable() throws Exception {
		var text = text(new Random(4), 0x20);
		var widths = "[{\"from\": \"0\", \"to\": \"9\", \"left\": 1, \"right\": 5}]";
		var table = read(text, "[]");
		assertSame(table, read(text, "[]"));
		assertNotSame(table, read(text, widths));
		assertSame(read(text, widths), read(text, widths));
		assertNotSame(table, read(text(new Random(5), 0x20), "[]"));
	}

	@AfterEach
	void forget() {
		FontSelection.clear();
	}

	@Test
	void theProviderHasTheSameLetters() throws Exception {
		var letters = letters(1);
		var provider = provider(letters);
		assertEquals(letters.keySet(), provider.getSupportedGlyphs());
		var kept = UnihexProvider.class.getDeclaredField("glyphs");
		kept.setAccessible(true);
		assertNull(kept.get(provider), "still has them the old way as well");
		for (int letter = 0; letter < 0x3100; letter++) {
			var expected = (UnbakedGlyph) letters.get(letter);
			var got = provider.getGlyph(letter);
			if (expected == null) {
				assertNull(got);
				continue;
			}
			for (boolean bold : new boolean[] {false, true}) {
				assertEquals(expected.info().getAdvance(bold), got.info().getAdvance(bold));
			}
		}
	}

	@Test
	void whatWasSelectedAheadIsWhatMinecraftSelects() throws Exception {
		var all = new ArrayList<GlyphProvider.Conditional>();
		for (int seed = 1; seed <= 3; seed++) {
			all.add(new GlyphProvider.Conditional(provider(letters(seed)), FontOption.Filter.ALWAYS_PASS));
		}
		// Nobody needs this one a second time
		all.add(all.getFirst());
		all.add(new GlyphProvider.Conditional(new AllMissingGlyphProvider(), FontOption.Filter.ALWAYS_PASS));
		Set<FontOption> options = Set.of(FontOption.UNIFORM);
		var expected = ((FontSelection.Selector) new FontSet(null)).damascium$select(all, options);
		FontSelection.prepare((FontSelection.Selector) new FontSet(null), all, options);
		assertNotNull(FontSelection.take(List.copyOf(all), options));
		assertNull(FontSelection.take(all, Set.of()));
		var ready = ((FontSelection.Selector) new FontSet(null)).damascium$select(all, options);
		assertEquals(expected.active(), ready.active());
		assertEquals(expected.byWidth(), ready.byWidth());
		assertSame(FontSelection.take(all, options).active(), ready.active());
	}
}
