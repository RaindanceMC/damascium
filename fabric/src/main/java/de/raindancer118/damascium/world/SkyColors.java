package de.raindancer118.damascium.world;

import net.minecraft.core.Holder;
import net.minecraft.util.CubicSampler;
import net.minecraft.util.Mth;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.phys.Vec3;

/**
 * The 216 biomes around the eye whose colors Minecraft mixes into those of the sky and the fog, three times in every frame.
 * Remembers which of them are alike and asks for each color once. See docs/proof/world.md, theorem 9.
 */
public final class SkyColors {
	public interface Holding {
		SkyColors damascium$haze();
	}

	private static final int SIDE = 6;
	private static final int ALL = SIDE * SIDE * SIDE;
	/** How much each of them counts, before the blending between two places. */
	private static final double[] WEIGHTS = {0.0, 1.0, 4.0, 6.0, 4.0, 1.0, 0.0};

	private final int[] kinds = new int[ALL];
	private final Object[] biomes = new Object[ALL];
	/** For each kind the first place that has it. */
	private final int[] examples = new int[ALL];
	private final Vec3[] colors = new Vec3[ALL];
	private int different;
	private int fromX;
	private int fromY;
	private int fromZ;
	private boolean known;
	private RainBiomes rainfall;
	private final boolean remembers;

	/** @param remembers false if nobody says when chunks come and go */
	public SkyColors(boolean remembers) {
		this.remembers = remembers;
	}

	/**
	 * Nobody needs it until it rains.
	 * @return null if it could be out of date
	 */
	public RainBiomes rainfall() {
		if (rainfall == null && remembers) {
			rainfall = new RainBiomes();
		}
		return rainfall;
	}

	/** The chunk came, went or got other biomes. */
	public void change(int x, int z) {
		if (rainfall != null) {
			rainfall.forget(x, z);
		}
		if (x >= fromX >> 2 && x <= fromX + SIDE - 1 >> 2 && z >= fromZ >> 2 && z <= fromZ + SIDE - 1 >> 2) {
			known = false;
		}
	}

	public void change() {
		if (rainfall != null) {
			rainfall.forget();
		}
		known = false;
	}

	/** Same result as {@link CubicSampler#gaussianSampleVec3}, if the color is one of the biome at the place. */
	public Vec3 mix(Vec3 at, CubicSampler.Vec3Fetcher color, BiomeManager source) {
		int x = Mth.floor(at.x) - 2, y = Mth.floor(at.y) - 2, z = Mth.floor(at.z) - 2;
		if (!known || !remembers || x != fromX || y != fromY || z != fromZ) {
			fromX = x;
			fromY = y;
			fromZ = z;
			look(source);
		}
		for (int i = 0; i < different; i++) {
			int place = examples[i];
			colors[i] = color.fetch(x + place / (SIDE * SIDE), y + place / SIDE % SIDE, z + place % SIDE);
		}
		double partX = at.x - (x + 2), partY = at.y - (y + 2), partZ = at.z - (z + 2);
		double red = 0, green = 0, blue = 0, sum = 0;
		int place = 0;
		for (int i = 0; i < SIDE; i++) {
			double weightX = weight(partX, i);
			for (int j = 0; j < SIDE; j++) {
				double weightXY = weightX * weight(partY, j);
				for (int k = 0; k < SIDE; k++) {
					double weight = weightXY * weight(partZ, k);
					var one = colors[kinds[place++]];
					sum += weight;
					red += one.x * weight;
					green += one.y * weight;
					blue += one.z * weight;
				}
			}
		}
		return new Vec3(red, green, blue).scale(1.0 / sum);
	}

	private static double weight(double part, int i) {
		return Mth.lerp(part, WEIGHTS[i + 1], WEIGHTS[i]);
	}

	private void look(BiomeManager source) {
		different = 0;
		int place = 0;
		for (int i = 0; i < SIDE; i++) {
			for (int j = 0; j < SIDE; j++) {
				for (int k = 0; k < SIDE; k++, place++) {
					kinds[place] = kind(source.getNoiseBiomeAtQuart(fromX + i, fromY + j, fromZ + k), place);
				}
			}
		}
		known = true;
	}

	private int kind(Holder<Biome> holder, int place) {
		var biome = holder.value();
		for (int i = different - 1; i >= 0; i--) {
			if (biomes[i] == biome) {
				return i;
			}
		}
		biomes[different] = biome;
		examples[different] = place;
		return different++;
	}
}
