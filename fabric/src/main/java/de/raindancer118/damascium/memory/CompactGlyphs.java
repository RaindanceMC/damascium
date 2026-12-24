package de.raindancer118.damascium.memory;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import java.util.Arrays;
import net.minecraft.client.gui.font.CodepointMap;
import net.minecraft.client.gui.font.providers.UnihexProvider;

/**
 * The letters of the Unicode font. Minecraft keeps three objects for each of more than 100,000 letters, nearly all of which nobody ever
 * looks at. Here they are numbers in one long array, and a letter is put together again when somebody asks for it. Theorem 4 of
 * docs/proof/start.md.
 */
public final class CompactGlyphs {
	/**
	 * The lines of one letter within the long array.
	 *
	 * @param start where the first line is
	 */
	private record PackedLines(int[] data, int start, int bitWidth) implements UnihexProvider.LineData {
		@Override
		public int line(int line) {
			return switch (bitWidth) {
				case 8 -> data[start + line / 4] >>> 24 - line % 4 * 8 << 24;
				case 16 -> data[start + line / 2] >>> 16 - line % 2 * 16 << 16;
				default -> data[start + line];
			};
		}
	}

	private static final int LINES_PER_GLYPH = 16;
	private static final int BLOCK_SIZE = 256;

	/** For each block of letters where they are in the data, 0 for a letter that does not exist. Null for a block without any. */
	private final int[][] offsets = new int[(Character.MAX_CODE_POINT + 1) / BLOCK_SIZE][];
	/** For each letter the width in bits and the left and the right border in one number, then its lines, as many in one number as fit. */
	private final int[] data;

	private CompactGlyphs(CodepointMap<UnihexProvider.Glyph> glyphs) {
		var list = new IntArrayList(1 << 20);
		// No letter may start at 0
		list.add(0);
		glyphs.forEach((codePoint, glyph) -> {
			int block = codePoint / BLOCK_SIZE;
			if (offsets[block] == null) {
				offsets[block] = new int[BLOCK_SIZE];
			}
			offsets[block][codePoint % BLOCK_SIZE] = list.size();
			append(list, glyph);
		});
		data = list.toIntArray();
	}

	/** @return null if there is a letter that does not fit, because another mod has changed what letters can be */
	public static CompactGlyphs of(CodepointMap<UnihexProvider.Glyph> glyphs) {
		var fits = new boolean[] {true};
		glyphs.forEach((codePoint, glyph) -> fits[0] &= fits(glyph));
		return fits[0] ? new CompactGlyphs(glyphs) : null;
	}

	private static boolean fits(UnihexProvider.Glyph glyph) {
		int bits = glyph.contents().bitWidth();
		if (bits != 8 && bits != 16 && bits != 24 && bits != 32 || glyph.left() != (byte) glyph.left()
				|| glyph.right() != (byte) glyph.right()) {
			return false;
		}
		// Those of 24 and 32 bits have a number for each line, so nothing gets lost
		return bits >= 24 || hasOnlyLeadingBits(glyph.contents(), bits);
	}

	private static boolean hasOnlyLeadingBits(UnihexProvider.LineData lines, int bits) {
		int beyond = -1 >>> bits;
		for (int line = 0; line < LINES_PER_GLYPH; line++) {
			if ((lines.line(line) & beyond) != 0) {
				return false;
			}
		}
		return true;
	}

	private static void append(IntArrayList list, UnihexProvider.Glyph glyph) {
		var lines = glyph.contents();
		int bits = lines.bitWidth();
		list.add(bits << 16 | (glyph.left() & 0xFF) << 8 | glyph.right() & 0xFF);
		int linesPerNumber = switch (bits) {
			case 8 -> 4;
			case 16 -> 2;
			default -> 1;
		};
		for (int line = 0; line < LINES_PER_GLYPH; line += linesPerNumber) {
			int number = 0;
			for (int i = 0; i < linesPerNumber; i++) {
				number |= lines.line(line + i) >>> i * bits;
			}
			list.add(number);
		}
	}

	/** @return null if there is no such letter */
	public UnihexProvider.Glyph get(int codePoint) {
		var block = offsets[codePoint / BLOCK_SIZE];
		int offset = block == null ? 0 : block[codePoint % BLOCK_SIZE];
		if (offset == 0) {
			return null;
		}
		int head = data[offset];
		return new UnihexProvider.Glyph(new PackedLines(data, offset + 1, head >> 16), (byte) (head >> 8), (byte) head);
	}

	/** @return all letters that exist */
	public IntSet codePoints() {
		var codePoints = new IntOpenHashSet();
		for (int block = 0; block < offsets.length; block++) {
			for (int i = 0; offsets[block] != null && i < BLOCK_SIZE; i++) {
				if (offsets[block][i] != 0) {
					codePoints.add(block * BLOCK_SIZE + i);
				}
			}
		}
		return codePoints;
	}

	/** @return the memory for all letters, for tests */
	int byteSize() {
		return data.length * 4 + offsets.length * 4
				+ Arrays.stream(offsets).mapToInt(block -> block == null ? 0 : BLOCK_SIZE * 4 + 16).sum();
	}
}
