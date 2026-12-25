package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** The proof is in docs/proof/far.md. */
class FarQuadsTest {
	private static final int SECTION = 0xABCDEF;
	/** For each side the corners as Distant Horizons writes them: which ends of the face along x, y and z they are at, and the push. */
	private static final int[][] ENDS = {{1, 5, 4, 0}, {0, 4, 5, 1}, {0, 2, 3, 1}, {1, 3, 2, 0}, {0, 4, 6, 2}, {2, 6, 4, 0}};
	private static final int[][] PUSHES = {{0x31, 0x11, 0x13, 0x33}, {0x33, 0x13, 0x11, 0x31}, {0x0F, 0x07, 0x05, 0x0D},
		{0x0D, 0x05, 0x07, 0x0F}, {0x3C, 0x1C, 0x14, 0x34}, {0x34, 0x14, 0x1C, 0x3C}};

	private final Random random = new Random(42);
	private final FarQuads packer = new FarQuads();

	/**
	 * @param alpha bits that it has for certain
	 * @return eight longs, two for each corner
	 */
	private long[] plain(int extent, int alpha) {
		int side = random.nextInt(6);
		int[] low = {random.nextInt(extent), random.nextInt(extent), random.nextInt(extent)};
		int[] size = {random.nextInt(extent), random.nextInt(extent), random.nextInt(extent)};
		int light = random.nextInt(256);
		int bottom = random.nextInt() | alpha << 24;
		int top = side < 2 || random.nextBoolean() ? bottom : random.nextInt() | alpha << 24;
		long look = random.nextInt(32) | side << 8;
		var quad = new long[8];
		for (int i = 0; i < 4; i++) {
			int ends = ENDS[side][i];
			for (int axis = 0; axis < 3; axis++) {
				quad[2 * i] |= (long) (low[axis] + (ends >> axis & 1) * size[axis]) << 16 * axis;
			}
			quad[2 * i] |= (long) (light | PUSHES[side][i] << 8) << 48;
			quad[2 * i + 1] = Integer.toUnsignedLong((ends & 2) == 0 ? bottom : top) | look << 32;
		}
		return quad;
	}

	private static ByteBuffer bytes(List<long[]> quads) {
		var data = ByteBuffer.allocateDirect(64 * quads.size()).order(ByteOrder.nativeOrder());
		quads.forEach(quad -> Arrays.stream(quad).forEach(data::putLong));
		return data.flip();
	}

	/** @return what a shader reads of a corner: all of a whole face, of the others anything but the two bytes for textures */
	private static long[] visible(long[] quad, boolean isWhole) {
		var seen = quad.clone();
		for (int i = 1; !isWhole && i < 8; i += 2) {
			seen[i] &= 0xFFFFFFFFFFFFL;
		}
		return seen;
	}

	/** Like farpack.glsl. */
	private long[] unpack(int entry) {
		var words = new int[4 * FarQuads.WORDS];
		packer.entries().slice(entry * FarQuads.BYTES, Math.min(4 * FarQuads.BYTES, packer.entries().limit() - entry * FarQuads.BYTES))
				.order(ByteOrder.nativeOrder()).asIntBuffer().get(words, 0,
						Math.min(words.length, packer.entries().limit() / 4 - entry * FarQuads.WORDS));
		var quad = new long[8];
		int side = words[2] >>> 29;
		for (int i = 0; i < 4; i++) {
			if (side == FarQuads.WHOLE) {
				int at = i * FarQuads.WORDS;
				quad[2 * i] = Integer.toUnsignedLong(words[at]) | (long) words[at + 1] << 32;
				quad[2 * i + 1] = Integer.toUnsignedLong(words[at + 3]) | (long) words[at + 4] << 32;
				continue;
			}
			int corner = FarQuads.CORNERS[side] >>> 8 * i;
			int along = (corner & 1) * (words[1] >>> 16);
			int across = (corner >> 1 & 1) * (words[2] & 0xFFFF);
			int x = (words[0] & 0xFFFF) + (side < 4 ? along : 0);
			int y = (words[0] >>> 16) + (side < 2 ? 0 : across);
			int z = (words[1] & 0xFFFF) + (side < 2 ? across : side < 4 ? 0 : along);
			int light = words[2] >>> 16 & 0xFF | (corner >> 2 & 0x3F) << 8;
			quad[2 * i] = x | (long) y << 16 | (long) z << 32 | (long) light << 48;
			quad[2 * i + 1] = Integer.toUnsignedLong(side > 1 && (corner & 2) != 0 ? words[4] : words[3])
					| (long) (words[2] >>> 24 & 31 | side << 8) << 32;
		}
		return quad;
	}

	private int side(int entry) {
		return packer.entries().getInt(entry * FarQuads.BYTES + 8) >>> 29;
	}

	/** @return the faces that come out, in their order */
	private List<long[]> packed(List<long[]> quads) {
		int entries = packer.pack(bytes(quads), quads.size(), false);
		FarQuads.belongTo(SECTION, packer.blocks());
		assertEquals(0, entries % Quads.BLOCK);
		assertEquals(entries * FarQuads.BYTES, packer.entries().remaining());
		assertEquals(entries / Quads.BLOCK * FarQuads.BLOCK_BYTES, packer.blocks().remaining());
		var found = new ArrayList<long[]>();
		for (int entry = 0; entry < entries; entry++) {
			if (side(entry) != FarQuads.REST) {
				found.add(unpack(entry));
				assertIsInBlock(entry);
			}
		}
		return found;
	}

	private void assertIsInBlock(int entry) {
		int at = entry / Quads.BLOCK * FarQuads.BLOCK_BYTES;
		int[] words = new int[FarQuads.BLOCK_BYTES / 4];
		packer.blocks().slice(at, FarQuads.BLOCK_BYTES).order(ByteOrder.nativeOrder()).asIntBuffer().get(words);
		int[] low = {words[0] & 0xFFFF, words[0] >>> 16, words[1] & 0xFFFF};
		int[] high = {words[1] >>> 16, words[2] & 0xFFFF, words[2] >>> 16};
		assertEquals(SECTION, words[3] & 0xFFFFFF);
		assertTrue((words[3] >>> 24 >> side(entry) & 1) != 0);
		var quad = unpack(entry);
		for (int i = 0; i < 4; i++) {
			for (int axis = 0; axis < 3; axis++) {
				int place = (int) (quad[2 * i] >>> 16 * axis) & 0xFFFF;
				assertTrue(low[axis] <= place && place <= high[axis]);
			}
		}
		if (side(entry) == FarQuads.WHOLE) {
			assertTrue(entry % Quads.BLOCK <= Quads.BLOCK - 4);
			for (int i = 1; i < 4; i++) {
				assertEquals(FarQuads.REST, side(entry + i));
			}
		}
	}

	private static List<String> texts(List<long[]> quads) {
		return quads.stream().map(Arrays::toString).toList();
	}

	@Test
	void aPlainFaceTakesOneEntry() {
		var quad = plain(4096, 0);
		assertEquals(Quads.BLOCK, packer.pack(bytes(List.of(quad)), 1, false));
		assertTrue(side(0) < 6);
		assertEquals(FarQuads.REST, side(1));
		assertEquals(Arrays.toString(visible(quad, false)), Arrays.toString(unpack(0)));
	}

	@Test
	void everyFaceComesOutAsItWentIn() {
		for (int round = 0; round < 300; round++) {
			int extent = 1 << 1 + random.nextInt(15);
			boolean isOpaque = random.nextBoolean();
			var quads = new ArrayList<long[]>();
			var expected = new ArrayList<long[]>();
			for (int i = 20 + random.nextInt(300); i >= 0; i--) {
				var quad = plain(extent, isOpaque ? 0xFF : 0);
				boolean isWhole = random.nextInt(8) == 0;
				if (isWhole) {
					// Any other bit
					quad[1 + random.nextInt(7)] ^= 1L << random.nextInt(24);
				}
				quads.add(quad);
				expected.add(quad);
			}
			var found = texts(packed(quads));
			// A changed bit may give another plain face
			var texts = expected.stream().map(quad -> {
				packer.pack(bytes(List.of(quad)), 1, false);
				return Arrays.toString(visible(quad, side(0) == FarQuads.WHOLE));
			}).toList();
			assertEquals(isOpaque ? texts.stream().sorted().toList() : texts, isOpaque ? found.stream().sorted().toList() : found);
		}
	}

	@Test
	void everythingAFaceCannotSayMakesItWhole() {
		for (int i = 0; i < 2000; i++) {
			var quad = plain(4096, 0);
			switch (random.nextInt(3)) {
				case 0 -> quad[7] ^= 1L << 32 + random.nextInt(16);
				case 1 -> quad[2 * random.nextInt(4)] ^= 1L << 48 + random.nextInt(16);
				default -> {
					for (int corner = 1; corner < 8; corner += 2) {
						quad[corner] |= 32L + random.nextInt(3) << 32;
					}
				}
			}
			packer.pack(bytes(List.of(quad)), 1, false);
			assertEquals(FarQuads.WHOLE, side(0));
			assertEquals(Arrays.toString(quad), Arrays.toString(unpack(0)));
		}
	}

	@Test
	void whatIsCloseTogetherSharesABlock() {
		var quads = new ArrayList<long[]>();
		for (int i = 0; i < 1 << 14; i++) {
			var quad = new long[8];
			long place = i * 97 % 128 * 32 | (long) (i * 89 % 128 * 32) << 32;
			for (int corner = 0; corner < 4; corner++) {
				int ends = ENDS[1][corner];
				quad[2 * corner] = place + (ends & 1) * 32 + ((long) (ends >> 2) * 32 << 32) + ((long) PUSHES[1][corner] << 56);
				quad[2 * corner + 1] = 1L << 40 | 0xFF000000L;
			}
			quads.add(quad);
		}
		int blocks = packer.pack(bytes(quads), quads.size(), false) / Quads.BLOCK;
		assertEquals(quads.size() / Quads.BLOCK, blocks);
		long area = 0;
		for (int block = 0; block < blocks; block++) {
			int at = block * FarQuads.BLOCK_BYTES;
			int width = (packer.blocks().getInt(at + 4) >>> 16) - (packer.blocks().getInt(at) & 0xFFFF);
			int depth = (packer.blocks().getInt(at + 8) >>> 16) - (packer.blocks().getInt(at + 4) & 0xFFFF);
			area += (long) width * depth;
		}
		assertTrue(area < 2L * 4096 * 4096, "blocks cover the section " + area / 4096.0 / 4096 + " times");
	}

	@Test
	void theShaderHasTheSameCorners() {
		var text = ShaderTexts.read("farpack.glsl");
		var table = Pattern.compile("uint\\[6]\\(([^)]*)\\)").matcher(text);
		assertTrue(table.find());
		var expected = Arrays.stream(FarQuads.CORNERS).mapToObj(corners -> String.format("0x%08Xu", corners)).toList();
		assertEquals(String.join(", ", expected), table.group(1));
	}
}
