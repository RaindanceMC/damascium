package de.raindancer118.damascium.ground;

import java.util.function.BiFunction;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseChunk;

/** For {@link DensityFunctions.WeirdScaledSampler}, in which another function decides about the scale. */
final class WeirdNoise extends ColumnCache {
	private final DensityFunctions.WeirdScaledSampler original;
	private final ColumnNoise noise;

	WeirdNoise(DensityFunctions.WeirdScaledSampler original) {
		super(original);
		this.original = original;
		noise = new ColumnNoise(original.noise().noise());
	}

	/** @return makes the same one for other chunks, without holding on to the function that decides here */
	static BiFunction<NoiseChunk, DensityFunction, DensityFunction> builder(DensityFunctions.WeirdScaledSampler original) {
		var noise = original.noise();
		var rarity = original.rarityValueMapper();
		return (chunk, input) -> ColumnCache.of(new DensityFunctions.WeirdScaledSampler(input, noise, rarity));
	}

	@Override
	DensityFunctions.WeirdScaledSampler original() {
		return original;
	}

	@Override
	public double compute(FunctionContext place) {
		return compute(place, original.input().compute(place));
	}

	@Override
	public void fillArray(double[] values, ContextProvider places) {
		original.input().fillArray(values, places);
		for (int i = 0; i < values.length; i++) {
			values[i] = compute(places.forIndex(i), values[i]);
		}
	}

	private double compute(FunctionContext place, double input) {
		double rarity = original.rarityValueMapper().mapper.get(input);
		return rarity * Math.abs(noise.valueAt(place.blockX() / rarity, place.blockY() / rarity, place.blockZ() / rarity));
	}
}
