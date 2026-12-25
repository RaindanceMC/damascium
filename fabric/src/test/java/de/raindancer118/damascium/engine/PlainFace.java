package de.raindancer118.damascium.engine;

import java.util.List;
import java.util.stream.IntStream;

/** What {@link FarFaces#add} was told, for other packages. */
public record PlainFace(int side, int x, int y, int z, int along, int across, int light, int material, int color, int texture, int edges) {
	public static List<PlainFace> of(FarFaces faces) {
		return IntStream.range(0, faces.count()).mapToObj(face -> {
			var words = new int[FarQuads.WORDS];
			System.arraycopy(faces.entries(), face * FarQuads.WORDS, words, 0, words.length);
			int light = words[2] >>> 16 & 0xFF;
			return new PlainFace(words[2] >>> 29, words[0] & 0xFFFF, words[0] >>> 16, words[1] & 0xFFFF, words[1] >>> 16, words[2] & 0xFFFF,
					(light & 0xF) << 4 | light >> 4, words[2] >>> 24 & 31, words[3], words[4] & 0xFFFF, words[4] >>> 16);
		}).toList();
	}
}
