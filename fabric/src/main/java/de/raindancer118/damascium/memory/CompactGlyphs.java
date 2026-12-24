package de.raindancer118.damascium.memory;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import java.util.Arrays;
import net.minecraft.client.gui.font.CodepointMap;
import net.minecraft.client.gui.font.providers.UnihexProvider;

/**
 * The letters of the Unicode font. Minecraft keeps three objects for each of more than 100,000, nearly all of which nobody ever looks at.
 * Here they
 * are numbers in one long list, and a letter somebody asks for is put together from them. docs/proof/start.md, theorem 4.
 */
public final class CompactGlyphs {
	private static final int LINES = 16;
	private static final int BLOCK = 256;

	/** Where the lines of a letter begin in the long list, plus how wide they are. */
	private record Lines(int[] data, int at, int bitWidth) implements UnihexProvider.LineData {
		@Override
		public int line(int line) {
			return switch (bitWidth) {
				case 8 -> data[at + line / 4] >>> 24 - line % 4 * 8 << 24;
				case 16 -> data[at + line / 2] >>> 16 - line % 2 * 16 << 16;
				default -> data[at + line];
			};
		}
	}

	/** Of 256 letters each: where they are in the data, 0 for those that do not exist. */
	private final int[][] places = new int[(Character.MAX_CODE_POINT + 1) / BLOCK][];
	/** For each letter the number of bits per line, left and right border, then its lines, as many in one number as fit. */
	private final int[] data;

	private CompactGlyphs(CodepointMap<UnihexProvider.Glyph> all) {
		var list = new IntArrayList(1 << 20);
		list.add(0);
		all.forEach((letter, glyph) -> {
			var block = places[letter / BLOCK];
			if (block == null) {
				block = places[letter / BLOCK] = new int[BLOCK];
			}
			block[letter % BLOCK] = list.size();
			append(list, glyph);
		});
		data = list.toIntArray();
	}

	/** Null if there is a letter that does not fit, because another mod has changed what letters can be. */
	public static CompactGlyphs of(CodepointMap<UnihexProvider.Glyph> all) {
		var fits = new boolean[] {true};
		all.forEach((letter, glyph) -> fits[0] &= fits(glyph));
		return fits[0] ? new CompactGlyphs(all) : null;
	}

	private static boolean fits(UnihexProvider.Glyph glyph) {
		int bits = glyph.contents().bitWidth();
		if (bits != 8 && bits != 16 && bits != 24 && bits != 32 || glyph.left() != (byte) glyph.left()
				|| glyph.right() != (byte) glyph.right()) {
			return false;
		}
		int beyond = bits < 32 ? -1 >>> bits : 0;
		for (int line = 0; line < LINES; line++) {
			if (bits < 24 && (glyph.contents().line(line) & beyond) != 0) {
				return false;
			}
		}
		return true;
	}

	private static void append(IntArrayList list, UnihexProvider.Glyph glyph) {
		var lines = glyph.contents();
		int bits = lines.bitWidth();
		list.add(bits << 16 | (glyph.left() & 0xFF) << 8 | glyph.right() & 0xFF);
		int together = bits == 8 ? 4 : bits == 16 ? 2 : 1;
		for (int line = 0; line < LINES; line += together) {
			int number = 0;
			for (int i = 0; i < together; i++) {
				number |= lines.line(line + i) >>> i * bits;
			}
			list.add(number);
		}
	}

	/** Null if there is none. */
	public UnihexProvider.Glyph get(int letter) {
		var block = places[letter / BLOCK];
		int at = block == null ? 0 : block[letter % BLOCK];
		if (at == 0) {
			return null;
		}
		int head = data[at];
		return new UnihexProvider.Glyph(new Lines(data, at + 1, head >> 16), (byte) (head >> 8), (byte) head);
	}

	public IntSet letters() {
		var letters = new IntOpenHashSet();
		for (int block = 0; block < places.length; block++) {
			for (int i = 0; places[block] != null && i < BLOCK; i++) {
				if (places[block][i] != 0) {
					letters.add(block * BLOCK + i);
				}
			}
		}
		return letters;
	}

	int bytes() {
		return data.length * 4 + places.length * 4 + Arrays.stream(places).mapToInt(block -> block == null ? 0 : BLOCK * 4 + 16).sum();
	}
}
