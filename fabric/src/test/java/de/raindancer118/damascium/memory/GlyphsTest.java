package de.raindancer118.damascium.memory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Random;
import net.minecraft.client.gui.font.CodepointMap;
import net.minecraft.client.gui.font.providers.UnihexProvider;
import org.junit.jupiter.api.Test;

class GlyphsTest {
	private static final int[] DIGITS = {32, 64, 96, 128};

	/** As Minecraft reads it from a file. */
	private static CodepointMap<UnihexProvider.Glyph> read(Random random, int count) throws IOException {
		var text = new StringBuilder();
		var letters = new HashSet<Integer>();
		while (letters.size() < count) {
			// Close together like in a real font, and the very last one
			int letter = letters.isEmpty() ? Character.MAX_CODE_POINT : random.nextInt(0x4000) + (random.nextBoolean() ? 0 : 0x1E000);
			if (letters.add(letter)) {
				text.append(String.format(letter > 0xFFFFF ? "%06X:" : letter > 0xFFFF ? "%05X:" : "%04X:", letter));
				for (int i = DIGITS[random.nextInt(4)]; i > 0; i--) {
					text.append(Character.toUpperCase(Character.forDigit(random.nextInt(16), 16)));
				}
				text.append('\n');
			}
		}
		var all = new CodepointMap<UnihexProvider.Glyph>(UnihexProvider.Glyph[]::new, UnihexProvider.Glyph[][]::new);
		UnihexProvider.readFromStream(new ByteArrayInputStream(text.toString().getBytes(StandardCharsets.US_ASCII)),
			(letter, lines) -> all.put(letter, new UnihexProvider.Glyph(lines, (byte) random.nextInt(), (byte) random.nextInt())));
		return all;
	}

	@Test
	void everyLetterLooksTheSame() throws IOException {
		var random = new Random(5);
		var all = read(random, 20_000);
		var packed = Glyphs.of(all);
		assertNotNull(packed);
		assertEquals(all.keySet(), packed.letters());
		for (int letter = 0; letter <= Character.MAX_CODE_POINT; letter++) {
			var expected = all.get(letter);
			var got = packed.get(letter);
			if (expected == null) {
				assertNull(got);
				continue;
			}
			assertEquals(expected.left(), got.left());
			assertEquals(expected.right(), got.right());
			assertEquals(expected.getAdvance(), got.getAdvance());
			assertEquals(expected.getBoldOffset(), got.getBoldOffset());
			assertEquals(expected.contents().bitWidth(), got.contents().bitWidth());
			assertEquals(expected.contents().mask(), got.contents().mask());
			for (int line = 0; line < 16; line++) {
				assertEquals(expected.contents().line(line), got.contents().line(line));
			}
		}
		// Three objects per letter would be more than 90
		assertTrue(packed.bytes() / 20_000 < 80);
	}

	@Test
	void whatDoesNotFitStaysAsItIs() throws IOException {
		var all = read(new Random(6), 100);
		all.put('a', new UnihexProvider.Glyph(all.get(all.keySet().iterator().nextInt()).contents(), 0, 200));
		assertNull(Glyphs.of(all));
	}
}
