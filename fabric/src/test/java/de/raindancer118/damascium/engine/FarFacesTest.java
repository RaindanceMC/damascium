package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.HashSet;
import java.util.Random;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class FarFacesTest {
	private static final int FACES = 3000;

	private final Random random = new Random(19);
	private final FarFaces faces = new FarFaces();

	/** Each face takes one entry then, and not the four of those that {@link FarQuads} does not know. */
	@Test
	void everyFaceIsAPlainOne() {
		for (int i = 0; i < FACES; i++) {
			faces.add(random.nextInt(6), random.nextInt(1000), random.nextInt(1000), random.nextInt(1000), 1 + random.nextInt(64),
					1 + random.nextInt(64), random.nextInt(256), random.nextInt(16), random.nextInt() | 0xFF << 24, 1 + i, i & 0xFF);
		}
		var packer = new FarQuads();
		int entries = packer.pack(faces.data(), faces.count(), 7, true);
		assertEquals(Quads.whole(FACES), entries);
		var textures = new HashSet<Integer>();
		for (int entry = 0; entry < entries; entry++) {
			int side = packer.entries().getInt(entry * FarQuads.BYTES + 8) >>> 29;
			assertNotEquals(FarQuads.WHOLE, side);
			if (side != FarQuads.REST) {
				int look = packer.entries().getInt(entry * FarQuads.BYTES + 16);
				textures.add(look & 0xFFFF);
				assertEquals((look & 0xFFFF) - 1 & 0xFF, look >>> 16);
			}
		}
		assertEquals(IntStream.rangeClosed(1, FACES).boxed().collect(Collectors.toSet()), textures);
	}

	/** The light of the sky comes first, as shader packs know it from Distant Horizons. */
	@Test
	void theCornersAreWhereTheFaceIs() {
		faces.add(FarFaces.EAST, 10, 20, 30, 4, 7, 0xF3, 9, 0xFF000001, 0x9876, 0xA5);
		var data = faces.data();
		int low = 0;
		for (int corner = 0; corner < 4; corner++) {
			int at = corner * 16;
			assertEquals(10, data.getShort(at));
			boolean isLow = data.getShort(at + 2) == 20;
			assertEquals(isLow ? 20 : 27, data.getShort(at + 2));
			assertEquals(0, (data.getShort(at + 4) - 30) % 4);
			assertEquals(0x3F, data.get(at + 6) & 0xFF);
			assertEquals(0xFF000001, data.getInt(at + 8));
			boolean isLast = !isLow && data.getShort(at + 4) == 34;
			assertEquals((short) (isLast ? 0xA5 : 0x9876), data.getShort(at + 14));
			assertEquals(9, data.get(at + 12));
			assertEquals(FarFaces.EAST, data.get(at + 13));
			low += isLow ? 1 : 0;
		}
		assertEquals(2, low);
		faces.clear();
		assertEquals(0, faces.count());
		assertEquals(0, faces.data().remaining());
	}
}
