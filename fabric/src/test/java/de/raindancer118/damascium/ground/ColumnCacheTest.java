package de.raindancer118.damascium.ground;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Arrays;
import java.util.List;
import java.util.Random;
import net.minecraft.core.Holder;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.synth.BlendedNoise;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ColumnCacheTest {
	private final Random random = new Random(118);

	@BeforeAll
	static void prepare() {
		Planet.prepare();
	}

	private DensityFunction.NoiseHolder noise() {
		var amplitudes = new double[1 + random.nextInt(6)];
		for (int i = 0; i < amplitudes.length; i++) {
			// Octaves with a weight of 0 do not exist
			amplitudes[i] = random.nextInt(4) == 0 ? 0 : random.nextDouble() * 2;
		}
		amplitudes[random.nextInt(amplitudes.length)] = 1;
		int first = -random.nextInt(11);
		var parameters = new NormalNoise.NoiseParameters(first, amplitudes[0], Arrays.copyOfRange(amplitudes, 1, amplitudes.length));
		return new DensityFunction.NoiseHolder(Holder.direct(parameters),
				NormalNoise.create(RandomSource.create(random.nextLong()), parameters));
	}

	private double scale() {
		return List.of(1.0, 0.0, 0.25, 8.0, random.nextDouble() * 3, -random.nextDouble()).get(random.nextInt(6));
	}

	private int far() {
		return random.nextInt(3) == 0 ? random.nextInt(60_000_000) - 30_000_000 : random.nextInt(2000) - 1000;
	}

	/** Columns in steps, places out of order, the same place again, and single ones in between. */
	private void compare(DensityFunction expected, int columns) {
		var actual = ColumnCache.of(expected);
		assertNotSame(expected, actual);
		assertEquals(expected.minValue(), actual.minValue());
		assertEquals(expected.maxValue(), actual.maxValue());
		int x = 0;
		int z = 0;
		for (int column = 0; column < columns; column++) {
			x = random.nextInt(4) == 0 ? x : random.nextInt(8) == 0 ? 0 : far();
			z = random.nextInt(4) == 0 ? z : random.nextInt(8) == 0 ? 0 : far();
			int step = random.nextInt(3) == 0 ? 1 : 8;
			int count = random.nextInt(4) == 0 ? 1 : 49;
			for (int i = 0; i < count; i++) {
				int y = random.nextInt(6) == 0 ? random.nextInt(5000) - 2500 : -64 + i * step;
				var place = new DensityFunction.SinglePointContext(x, y, z);
				assertEquals(Double.doubleToRawLongBits(expected.compute(place)), Double.doubleToRawLongBits(actual.compute(place)));
			}
		}
	}

	@Test
	void plainOnesAreTheSame() {
		for (int round = 0; round < 1500; round++) {
			compare(new DensityFunctions.Noise(noise(), scale(), scale()), 12);
		}
	}

	@Test
	void weirdOnesAreTheSame() {
		for (int round = 0; round < 800; round++) {
			var input = new DensityFunctions.Noise(noise(), 1, 1);
			var kinds = DensityFunctions.WeirdScaledSampler.RarityValueMapper.values();
			compare(new DensityFunctions.WeirdScaledSampler(input, noise(), kinds[random.nextInt(kinds.length)]), 12);
		}
	}

	@Test
	void blendedOnesAreTheSame() {
		for (int round = 0; round < 400; round++) {
			compare(new BlendedNoise(RandomSource.create(random.nextLong()), scale(), scale(), 1 + random.nextInt(160),
					1 + random.nextInt(320), 1 + random.nextInt(8)), 12);
		}
	}

	@Test
	void leavesTheRestAlone() {
		for (var any : List.of(DensityFunctions.zero(), DensityFunctions.yClampedGradient(0, 1, 0, 1),
				new DensityFunctions.Noise(new DensityFunction.NoiseHolder(noise().noiseData()), 1, 1))) {
			assertSame(any, ColumnCache.of(any));
		}
	}
}
