package de.raindancer118.damascium.engine;

import java.util.Arrays;
import java.util.stream.Stream;

/** The shaders that draw terrain the way Minecraft does: terrain.vsh and terrain.fsh, with a set of defines for each layer and use. */
final class TerrainPrograms {
	private static final String[] ALPHA_TEST = {"OPAQUE", "ALPHA_TEST 0.5", "ALPHA_TEST 0.1"};

	private TerrainPrograms() {}

	/**
	 * @param pages see {@link CornerViews#pages(int)}
	 * @param mood see {@link Mood#parts()}
	 * @return one per layer, for draws that go through whole runs of quads
	 */
	static Program[] ofAllLayers(int pages, int mood) {
		var programs = Arrays.copyOf(ofOpaqueLayers(pages, mood), Layer.COUNT);
		programs[Layer.TRANSLUCENT] = create(pages, Mood.of(Layer.TRANSLUCENT, mood), "WATER");
		programs[Layer.TRIPWIRE] = programs[Layer.CUTOUT];
		return programs;
	}

	static Program[] ofOpaqueLayers(int pages, int mood, String... defines) {
		var programs = new Program[Layer.OPAQUE];
		for (int layer = 0; layer < Layer.OPAQUE; layer++) {
			// Which quads may stand for both sides of a plane
			String pairs = layer == Layer.SOLID ? "SINGLE" : "FLOWERS";
			programs[layer] = create(pages, Mood.of(layer, mood),
					Stream.concat(Stream.of(defines), Stream.of(pairs, ALPHA_TEST[layer])).toArray(String[]::new));
		}
		return programs;
	}

	static Program create(int pages, int mood, String... defines) {
		return Program.draw("terrain", Stream.of(Stream.of(CornerViews.defines(pages)), Stream.of(defines), Mood.defines(mood).stream())
				.flatMap(all -> all).toArray(String[]::new));
	}

	/**
	 * Compiles everything that {@link LegacyRenderer} needs, to find out whether the graphics card can.
	 * @throws IllegalStateException if it cannot
	 */
	static void tryAll() {
		ofAllLayers(1, 0);
		ofOpaqueLayers(1, 0, "CLEAR");
	}
}
