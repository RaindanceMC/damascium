package de.raindancer118.damascium.engine;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** A fingerprint for each section, to compare what two versions build. */
public final class MeshPrints {
	private static final int SHAPE = 0;
	private static final int COLOR = 1;
	private static final int BOXES = 2;
	private static final int LIGHT = 3;

	private static final Map<String, String> PRINTS = new TreeMap<>();

	private MeshPrints() {}

	/** @param section its type is not public, and neither is that of the mesh */
	public static void add(Object section, Object mesh) {
		var at = (Section) section;
		var built = (Mesh) mesh;
		int[] hashes = opaque(built);
		PRINTS.put(String.format("%d %d %d", at.x, at.y, at.z),
				String.format("shape %08x color %08x boxes %08x light %08x blended %08x counts %s low %x high %x sight %x", hashes[SHAPE],
						hashes[COLOR], hashes[BOXES], hashes[LIGHT], blended(built), Arrays.toString(built.counts).replace(" ", ""),
						built.low, built.high, built.sight));
	}

	private static int[] opaque(Mesh mesh) {
		var quads = mesh.quads.asIntBuffer();
		int[] hashes = new int[4];
		for (int at = 0; at < mesh.opaque() * Quads.INTS; at++) {
			int value = quads.get(at);
			switch (at & 3) {
				// The lower half still belongs to the place
				case 1 -> {
					hashes[LIGHT] = 31 * hashes[LIGHT] + (value >>> 16);
					hashes[SHAPE] = 31 * hashes[SHAPE] + (value & 0xFFFF);
				}
				case 2 -> hashes[COLOR] = 31 * hashes[COLOR] + value;
				default -> hashes[SHAPE] = 31 * hashes[SHAPE] + value;
			}
		}
		var boxes = mesh.boxes.asIntBuffer();
		for (int i = 0; i < 2 * mesh.opaque(); i++) {
			hashes[BOXES] = 31 * hashes[BOXES] + boxes.get(i);
		}
		return hashes;
	}

	/** The same in any order, because that depends on where the camera was. */
	private static int blended(Mesh mesh) {
		var quads = mesh.quads.asIntBuffer();
		int sum = 0;
		for (int quad = mesh.opaque(); quad < mesh.total; quad++) {
			int hash = 1;
			for (int i = 0; i < Quads.INTS; i++) {
				hash = 31 * hash + quads.get(quad * Quads.INTS + i);
			}
			sum += hash * hash;
		}
		return sum;
	}

	public static List<String> all() {
		return PRINTS.entrySet().stream().map(entry -> entry.getKey() + ": " + entry.getValue()).toList();
	}
}
