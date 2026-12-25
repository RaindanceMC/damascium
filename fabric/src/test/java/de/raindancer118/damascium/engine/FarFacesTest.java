package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class FarFacesTest {
	private static final int FACES = 3000;

	private final Random random = new Random(19);

	private PlainFace face(int number, int alpha) {
		return new PlainFace(random.nextInt(6), random.nextInt(1000), random.nextInt(1000), random.nextInt(1000), 1 + random.nextInt(64),
				1 + random.nextInt(64), random.nextInt(256), random.nextInt(16), random.nextInt() & 0xFFFFFF | alpha << 24, 1 + number,
				random.nextInt(256));
	}

	private static FarFaces collected(List<PlainFace> all) {
		var faces = new FarFaces();
		all.forEach(face -> faces.add(face.side(), face.x(), face.y(), face.z(), face.along(), face.across(), face.light(),
				face.material(), face.color(), face.texture(), face.edges()));
		return faces;
	}

	/** Four corners for each face, with the light the other way round. */
	private static ByteBuffer asDistantHorizonsSendsThem(List<PlainFace> all) {
		var data = ByteBuffer.allocateDirect(all.size() * FarQuads.QUAD_BYTES).order(ByteOrder.nativeOrder());
		for (var face : all) {
			for (int corner = 0; corner < 4; corner++) {
				int ends = FarQuads.CORNERS[face.side()] >>> 8 * corner;
				int along = (ends & 1) * face.along();
				int across = (ends >> 1 & 1) * face.across();
				boolean isLevel = face.side() <= FarFaces.UP;
				boolean isAlongX = face.side() <= FarFaces.SOUTH;
				data.putShort((short) (face.x() + (isAlongX ? along : 0))).putShort((short) (face.y() + (isLevel ? 0 : across)))
						.putShort((short) (face.z() + (isLevel ? across : isAlongX ? 0 : along)));
				data.put((byte) (face.light() << 4 | face.light() >> 4)).put((byte) (ends >> 2 & 0x3F)).putInt(face.color())
						.put((byte) face.material()).put((byte) face.side()).putShort((short) 0);
			}
		}
		return data.flip();
	}

	/** @return the words of all entries that are faces */
	private static Stream<List<Integer>> entries(FarQuads packer, int count) {
		var entries = packer.entries();
		return IntStream.range(0, count)
				.mapToObj(entry -> IntStream.range(0, FarQuads.WORDS).mapToObj(word -> entries.getInt(entry * FarQuads.BYTES + 4 * word))
						.toList())
				.filter(words -> words.get(2) >>> 29 != FarQuads.REST);
	}

	private static List<List<Integer>> sorted(Stream<List<Integer>> entries) {
		var all = new ArrayList<>(entries.map(words -> words.subList(0, 4)).toList());
		all.sort((first, second) -> first.toString().compareTo(second.toString()));
		return all;
	}

	/** {@link FarQuads} checks each corner of those, so whatever it finds there is right. */
	@Test
	void anEntryIsWhatItsFourCornersBecome() {
		for (int alpha : new int[] {0xFF, 0x80}) {
			var all = IntStream.range(0, FACES).mapToObj(number -> face(number, alpha)).toList();
			var packer = new FarQuads();
			int count = packer.pack(collected(all));
			assertEquals(Quads.whole(FACES), count);
			var theirs = new FarQuads();
			assertEquals(count, theirs.pack(asDistantHorizonsSendsThem(all), FACES));
			assertEquals(sorted(entries(theirs, count)), sorted(entries(packer, count)));
			// Those that blend stay in their order, so the boxes around them are the same as well
			if (alpha != 0xFF) {
				assertEquals(theirs.blocks(), packer.blocks());
				assertEquals(all.stream().map(face -> face.texture() | face.edges() << 16).toList(),
						entries(packer, count).map(words -> words.get(4)).toList());
			}
		}
	}

	@Test
	void remembersWhatItWasTold() {
		var all = IntStream.range(0, FACES).mapToObj(number -> face(number, 0xFF)).toList();
		var faces = collected(all);
		assertEquals(all, PlainFace.of(faces));
		faces.clear();
		assertEquals(List.of(), PlainFace.of(faces));
	}
}
