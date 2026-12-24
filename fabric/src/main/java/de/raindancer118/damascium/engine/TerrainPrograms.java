package de.raindancer118.damascium.engine;

import java.util.Arrays;
import java.util.stream.Stream;

/** The shaders that draw terrain the way Minecraft does: terrain.vsh and terrain.fsh, with a set of defines for each layer and use. */
final class TerrainPrograms {
	private static final String[] ALPHA_TEST = {"OPAQUE", "ALPHA_TEST 0.5", "ALPHA_TEST 0.1"};

	private TerrainPrograms() {}

	/**
	 * @param pages see {@link CornerViews#pages(int)}
	 * @return one per layer, for draws that go through whole runs of quads
	 */
	static Program[] ofAllLayers(int pages) {
		var programs = Arrays.copyOf(ofOpaqueLayers(pages), Layer.COUNT);
		programs[Layer.TRANSLUCENT] = create(pages, "WATER");
		programs[Layer.TRIPWIRE] = programs[Layer.CUTOUT];
		return programs;
	}

	static Program[] ofOpaqueLayers(int pages, String... defines) {
		var programs = new Program[Layer.OPAQUE];
		for (int layer = 0; layer < Layer.OPAQUE; layer++) {
			// Which quads may stand for both sides of a plane
			String pairs = layer == Layer.SOLID ? "SINGLE" : "FLOWERS";
			programs[layer] = create(pages, Stream.concat(Stream.of(defines), Stream.of(pairs, ALPHA_TEST[layer])).toArray(String[]::new));
		}
		return programs;
	}

	static Program create(int pages, String... defines) {
		return Program.draw("terrain", Stream.concat(Stream.of(CornerViews.defines(pages)), Stream.of(defines)).toArray(String[]::new));
	}

	/**
	 * Compiles everything that {@link LegacyRenderer} needs, to find out whether the graphics card can.
	 * @throws IllegalStateException if it cannot
	 */
	static void tryAll() {
		ofAllLayers(1);
		ofOpaqueLayers(1, "CLEAR");
	}
}
