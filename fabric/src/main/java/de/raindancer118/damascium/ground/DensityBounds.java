package de.raindancer118.damascium.ground;

import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseChunk;

/**
 * Finds limits between which a density function stays within one cell, from the corners of the cell alone. If the limits already decide
 * that all blocks are air or stone, the function is never computed for them. Theorem 1 of docs/proof/ground.md, whose proof goes through
 * the classes below one by one.
 */
abstract class DensityBounds {
	/** What the roundings of three interpolations add up to at most, relative to the largest corner. */
	private static final double INTERPOLATION_ERROR = 0x1p-48;
	/** The same for {@code squeeze}, absolute. */
	private static final double SQUEEZE_ERROR = 0x1p-50;

	/** The limits in the last cell. */
	double low = Double.NEGATIVE_INFINITY;
	double high = Double.POSITIVE_INFINITY;

	/**
	 * Sets the limits for one cell of the current row.
	 *
	 * @param y of the cell among those of the chunk, from the bottom
	 * @param z of the cell in the row
	 */
	abstract void compute(int y, int z);

	/** @param noise the chunk that the function belongs to */
	static DensityBounds of(DensityFunction function, NoiseChunk noise) {
		return switch (function) {
			case NoiseChunk.NoiseInterpolator corners -> new Interpolated(corners);
			case NoiseChunk.CacheAllInCell cache -> of(cache.wrapped(), noise);
			case NoiseChunk.CacheOnce cache -> of(cache.wrapped(), noise);
			case NoiseChunk.Cache2D cache -> of(cache.wrapped(), noise);
			case DensityFunctions.HolderHolder holder -> of(holder.function().value(), noise);
			case DensityFunctions.Constant constant -> new Constant(constant.value());
			case DensityFunctions.Ap2 pair -> new TwoArguments(pair.type(), of(pair.argument1(), noise), of(pair.argument2(), noise),
					pair.argument2().minValue(), pair.argument2().maxValue());
			case DensityFunctions.MulOrAdd single ->
				new WithConstant(single.specificType() == DensityFunctions.MulOrAdd.Type.MUL, of(single.input(), noise), single.argument());
			case DensityFunctions.Mapped mapped -> new Mapped(mapped.type(), of(mapped.input(), noise));
			case DensityFunctions.Clamp clamp -> new Clamp(of(clamp.input(), noise), clamp.minValue(), clamp.maxValue());
			case DensityFunctions.RangeChoice choice ->
				new RangeChoice(of(choice.input(), noise), choice.minInclusive(), choice.maxExclusive(),
						of(choice.whenInRange(), noise), of(choice.whenOutOfRange(), noise));
			case Beardifier structures when (Object) structures instanceof StructureReach.Owner owner ->
				new Structures(owner.damascium$reach(), (GroundRules) noise);
			default -> new Unknown();
		};
	}

	void set(double low, double high) {
		this.low = low;
		this.high = high;
	}

	/** Of a function that nobody knows: it can have any value. */
	private static final class Unknown extends DensityBounds {
		@Override
		void compute(int y, int z) {}
	}

	/** Of a function that is the same everywhere. */
	private static final class Constant extends DensityBounds {
		Constant(double value) {
			set(value, value);
		}

		@Override
		void compute(int y, int z) {}
	}

	/** Of the ground around structures, which is 0 where none of them is near. */
	private static final class Structures extends DensityBounds {
		private final StructureReach structures;
		private final GroundRules noise;

		Structures(StructureReach structures, GroundRules noise) {
			this.structures = structures;
			this.noise = noise;
		}

		@Override
		void compute(int y, int z) {
			if (noise.damascium$isNearStructure(structures, y, z)) {
				set(Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY);
			} else {
				set(0, 0);
			}
		}
	}

	/** Between the smallest and the largest corner of the cell. */
	private static final class Interpolated extends DensityBounds {
		private final NoiseChunk.NoiseInterpolator corners;

		Interpolated(NoiseChunk.NoiseInterpolator corners) {
			this.corners = corners;
		}

		@Override
		void compute(int y, int z) {
			// Read anew for every cell, because Minecraft swaps the slices from one row to the next
			var west = corners.slice0;
			var east = corners.slice1;
			set(Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY);
			include(west[z], y);
			include(west[z + 1], y);
			include(east[z], y);
			include(east[z + 1], y);
			double error = Math.max(Math.abs(low), Math.abs(high)) * INTERPOLATION_ERROR + Double.MIN_NORMAL;
			set(low - error, high + error);
		}

		private void include(double[] column, int y) {
			low = Math.min(low, Math.min(column[y], column[y + 1]));
			high = Math.max(high, Math.max(column[y], column[y + 1]));
		}
	}

	/** Of a sum, a product, a minimum or a maximum of two functions. */
	private static final class TwoArguments extends DensityBounds {
		private final DensityFunctions.TwoArgumentSimpleFunction.Type type;
		private final DensityBounds a;
		private final DensityBounds b;
		/** The limits that the second function claims to have. Minecraft relies on them, right or wrong. */
		private final double claimedLow;
		private final double claimedHigh;

		TwoArguments(DensityFunctions.TwoArgumentSimpleFunction.Type type, DensityBounds a, DensityBounds b, double claimedLow,
				double claimedHigh) {
			this.type = type;
			this.a = a;
			this.b = b;
			this.claimedLow = claimedLow;
			this.claimedHigh = claimedHigh;
		}

		@Override
		void compute(int y, int z) {
			a.compute(y, z);
			b.compute(y, z);
			switch (type) {
				case ADD -> set(a.low + b.low, a.high + b.high);
				case MUL -> {
					double first = a.low * b.low;
					double second = a.low * b.high;
					double third = a.high * b.low;
					double fourth = a.high * b.high;
					set(Math.min(Math.min(first, second), Math.min(third, fourth)),
							Math.max(Math.max(first, second), Math.max(third, fourth)));
				}
				case MIN -> set(Math.min(a.low, b.low), Math.min(a.high, Math.max(b.high, claimedLow)));
				case MAX -> set(Math.max(a.low, Math.min(b.low, claimedHigh)), Math.max(a.high, b.high));
			}
		}
	}

	/** Of a function to which a constant is added, or which is multiplied by one. */
	private static final class WithConstant extends DensityBounds {
		private final boolean multiplies;
		private final DensityBounds a;
		private final double constant;

		WithConstant(boolean multiplies, DensityBounds a, double constant) {
			this.multiplies = multiplies;
			this.a = a;
			this.constant = constant;
		}

		@Override
		void compute(int y, int z) {
			a.compute(y, z);
			if (multiplies) {
				double first = a.low * constant;
				double second = a.high * constant;
				set(Math.min(first, second), Math.max(first, second));
			} else {
				set(a.low + constant, a.high + constant);
			}
		}
	}

	/** Of a formula that is applied to a function, like its square. */
	private static final class Mapped extends DensityBounds {
		private final DensityFunctions.Mapped.Type type;
		private final DensityBounds a;

		Mapped(DensityFunctions.Mapped.Type type, DensityBounds a) {
			this.type = type;
			this.a = a;
		}

		@Override
		void compute(int y, int z) {
			a.compute(y, z);
			switch (type) {
				case ABS -> set(leastMagnitude(), greatestMagnitude());
				case SQUARE -> {
					double least = leastMagnitude();
					double greatest = greatestMagnitude();
					set(least * least, greatest * greatest);
				}
				case CUBE -> set(a.low * a.low * a.low, a.high * a.high * a.high);
				case HALF_NEGATIVE -> set(a.low > 0 ? a.low : a.low * 0.5, a.high > 0 ? a.high : a.high * 0.5);
				case QUARTER_NEGATIVE -> set(a.low > 0 ? a.low : a.low * 0.25, a.high > 0 ? a.high : a.high * 0.25);
				case SQUEEZE -> set(squeeze(a.low) - SQUEEZE_ERROR, squeeze(a.high) + SQUEEZE_ERROR);
			}
		}

		private double leastMagnitude() {
			return a.low <= 0 && a.high >= 0 ? 0 : Math.min(Math.abs(a.low), Math.abs(a.high));
		}

		private double greatestMagnitude() {
			return Math.max(Math.abs(a.low), Math.abs(a.high));
		}

		private static double squeeze(double value) {
			double limited = Mth.clamp(value, -1.0, 1.0);
			return limited / 2.0 - limited * limited * limited / 24.0;
		}
	}

	/** Of a function that is cut off at two limits. */
	private static final class Clamp extends DensityBounds {
		private final DensityBounds a;
		private final double min;
		private final double max;

		Clamp(DensityBounds a, double min, double max) {
			this.a = a;
			this.min = min;
			this.max = max;
		}

		@Override
		void compute(int y, int z) {
			a.compute(y, z);
			set(Mth.clamp(a.low, min, max), Mth.clamp(a.high, min, max));
		}
	}

	/** Of a function that is one of two others, depending on the value of a third. */
	private static final class RangeChoice extends DensityBounds {
		private final DensityBounds input;
		private final double min;
		private final double max;
		private final DensityBounds inside;
		private final DensityBounds outside;

		/**
		 * @param min the first value for {@code inside}
		 * @param max the first one above that is for {@code outside} again
		 */
		RangeChoice(DensityBounds input, double min, double max, DensityBounds inside, DensityBounds outside) {
			this.input = input;
			this.min = min;
			this.max = max;
			this.inside = inside;
			this.outside = outside;
		}

		@Override
		void compute(int y, int z) {
			input.compute(y, z);
			if (input.high < min || input.low >= max) {
				outside.compute(y, z);
				set(outside.low, outside.high);
			} else if (input.low >= min && input.high < max) {
				inside.compute(y, z);
				set(inside.low, inside.high);
			} else {
				inside.compute(y, z);
				outside.compute(y, z);
				set(Math.min(inside.low, outside.low), Math.max(inside.high, outside.high));
			}
		}
	}
}
