package de.raindancer118.damascium.world;

import net.minecraft.core.Holder;
import net.minecraft.util.CubicSampler;
import net.minecraft.util.Mth;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.phys.Vec3;

/**
 * Mixes the colors of the 216 biomes around the eye for the sky and the fog, which Minecraft does three times in every frame. This class
 * remembers which of the biomes are the same and asks for each color only once. Used only by the render thread. Theorem 9 of
 * docs/proof/world.md.
 */
public final class SkyColors {
	/** Implemented by {@code ClientLevel}. */
	public interface Holding {
		SkyColors damascium$skyColors();
	}

	private static final int SIDE = 6;
	private static final int PLACES = SIDE * SIDE * SIDE;
	/** Minecraft's weights along one axis, before it interpolates between two of them. */
	private static final double[] WEIGHTS = {0.0, 1.0, 4.0, 6.0, 4.0, 1.0, 0.0};

	/** For each place the index of its biome. Places go by x, then y, then z. */
	private final int[] kinds = new int[PLACES];
	/** The different biomes, the first place of each one and its color in this frame. */
	private final Object[] biomes = new Object[PLACES];
	private final int[] firstPlaces = new int[PLACES];
	private final Vec3[] colors = new Vec3[PLACES];
	private int kindCount;
	/** The first of the places, in units of 4 blocks. */
	private int fromX;
	private int fromY;
	private int fromZ;
	private boolean isCurrent;
	private RainBiomes rainBiomes;
	private final boolean isNotified;

	/** @param isNotified whether somebody calls {@link #invalidateChunk} when chunks come and go. If not, nothing is remembered */
	public SkyColors(boolean isNotified) {
		this.isNotified = isNotified;
	}

	/** @return the biomes for rain and snow, or null if they could be out of date */
	public RainBiomes rainBiomes() {
		if (rainBiomes == null && isNotified) {
			rainBiomes = new RainBiomes();
		}
		return rainBiomes;
	}

	/** Has to be called when the chunk came, went or got other biomes. */
	public void invalidateChunk(int x, int z) {
		if (rainBiomes != null) {
			rainBiomes.invalidateChunk(x, z);
		}
		if (x >= fromX >> 2 && x <= fromX + SIDE - 1 >> 2 && z >= fromZ >> 2 && z <= fromZ + SIDE - 1 >> 2) {
			isCurrent = false;
		}
	}

	public void invalidate() {
		if (rainBiomes != null) {
			rainBiomes.clear();
		}
		isCurrent = false;
	}

	/**
	 * Gives the same result as {@link CubicSampler#gaussianSampleVec3}, if the color only depends on the biome at the place.
	 *
	 * @param at the place of the eye, in units of 4 blocks
	 */
	public Vec3 mix(Vec3 at, CubicSampler.Vec3Fetcher color, BiomeManager source) {
		int x = Mth.floor(at.x) - 2;
		int y = Mth.floor(at.y) - 2;
		int z = Mth.floor(at.z) - 2;
		if (!isCurrent || !isNotified || x != fromX || y != fromY || z != fromZ) {
			fromX = x;
			fromY = y;
			fromZ = z;
			readBiomes(source);
		}
		for (int i = 0; i < kindCount; i++) {
			int place = firstPlaces[i];
			colors[i] = color.fetch(x + place / (SIDE * SIDE), y + place / SIDE % SIDE, z + place % SIDE);
		}
		return weightedAverage(at.x - (x + 2), at.y - (y + 2), at.z - (z + 2));
	}

	/** Adds everything up in Minecraft's order, so that the result is the same to the last bit. */
	private Vec3 weightedAverage(double fractionX, double fractionY, double fractionZ) {
		double red = 0, green = 0, blue = 0, sum = 0;
		int place = 0;
		for (int i = 0; i < SIDE; i++) {
			double weightX = weight(fractionX, i);
			for (int j = 0; j < SIDE; j++) {
				double weightXY = weightX * weight(fractionY, j);
				for (int k = 0; k < SIDE; k++) {
					double weight = weightXY * weight(fractionZ, k);
					var color = colors[kinds[place++]];
					sum += weight;
					red += color.x * weight;
					green += color.y * weight;
					blue += color.z * weight;
				}
			}
		}
		return new Vec3(red, green, blue).scale(1.0 / sum);
	}

	private static double weight(double fraction, int i) {
		return Mth.lerp(fraction, WEIGHTS[i + 1], WEIGHTS[i]);
	}

	private void readBiomes(BiomeManager source) {
		kindCount = 0;
		int place = 0;
		for (int i = 0; i < SIDE; i++) {
			for (int j = 0; j < SIDE; j++) {
				for (int k = 0; k < SIDE; k++, place++) {
					kinds[place] = kindOf(source.getNoiseBiomeAtQuart(fromX + i, fromY + j, fromZ + k), place);
				}
			}
		}
		isCurrent = true;
	}

	/** @return the index of this biome, a new one if it has not been there yet */
	private int kindOf(Holder<Biome> holder, int place) {
		var biome = holder.value();
		// From the back, because most places have the same biome as the one before
		for (int i = kindCount - 1; i >= 0; i--) {
			if (biomes[i] == biome) {
				return i;
			}
		}
		biomes[kindCount] = biome;
		firstPlaces[kindCount] = place;
		return kindCount++;
	}
}
