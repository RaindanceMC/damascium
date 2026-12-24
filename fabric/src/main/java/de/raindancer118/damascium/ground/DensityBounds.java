package de.raindancer118.damascium.ground;

import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseChunk;

/** Between which two numbers a density function stays within one cell. docs/proof/ground.md, theorem 1. */
abstract class DensityBounds {
	private static final double ROUNDING = 0x1p-48;
	private static final double SQUEEZING = 0x1p-50;

	double low = Double.NEGATIVE_INFINITY;
	double high = Double.POSITIVE_INFINITY;

	/** @param y of the cell among those of the chunk, from the bottom */
	abstract void find(int y, int z);

	static DensityBounds of(DensityFunction function) {
		return switch (function) {
			case NoiseChunk.NoiseInterpolator corners -> new Cell(corners);
			case NoiseChunk.CacheAllInCell cache -> of(cache.wrapped());
			case NoiseChunk.CacheOnce cache -> of(cache.wrapped());
			case NoiseChunk.Cache2D cache -> of(cache.wrapped());
			case DensityFunctions.HolderHolder named -> of(named.function().value());
			case DensityFunctions.Constant constant -> new Fixed(constant.value());
			case DensityFunctions.Ap2 two ->
				new Two(two.type(), of(two.argument1()), of(two.argument2()), two.argument2().minValue(), two.argument2().maxValue());
			case DensityFunctions.MulOrAdd one ->
				new One(one.specificType() == DensityFunctions.MulOrAdd.Type.MUL, of(one.input()), one.argument());
			case DensityFunctions.Mapped mapped -> new Mapped(mapped.type(), of(mapped.input()));
			case DensityFunctions.Clamp clamp -> new Clamp(of(clamp.input()), clamp.minValue(), clamp.maxValue());
			case DensityFunctions.RangeChoice choice -> new Choice(of(choice.input()), choice.minInclusive(), choice.maxExclusive(),
					of(choice.whenInRange()), of(choice.whenOutOfRange()));
			case Beardifier ground when !ground.pieceIterator.hasNext() && !ground.junctionIterator.hasNext() -> new Fixed(0);
			default -> new Unknown();
		};
	}

	void set(double low, double high) {
		this.low = low;
		this.high = high;
	}

	private static final class Unknown extends DensityBounds {
		@Override
		void find(int y, int z) {}
	}

	private static final class Fixed extends DensityBounds {
		Fixed(double value) {
			set(value, value);
		}

		@Override
		void find(int y, int z) {}
	}

	private static final class Cell extends DensityBounds {
		private final NoiseChunk.NoiseInterpolator corners;

		Cell(NoiseChunk.NoiseInterpolator corners) {
			this.corners = corners;
		}

		@Override
		void find(int y, int z) {
			// Minecraft swaps the slices from one row of cells to the next
			var west = corners.slice0;
			var east = corners.slice1;
			set(Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY);
			take(west[z], y);
			take(west[z + 1], y);
			take(east[z], y);
			take(east[z + 1], y);
			double wide = Math.max(Math.abs(low), Math.abs(high)) * ROUNDING + Double.MIN_NORMAL;
			set(low - wide, high + wide);
		}

		private void take(double[] column, int y) {
			low = Math.min(low, Math.min(column[y], column[y + 1]));
			high = Math.max(high, Math.max(column[y], column[y + 1]));
		}
	}

	private static final class Two extends DensityBounds {
		private final DensityFunctions.TwoArgumentSimpleFunction.Type type;
		private final DensityBounds a;
		private final DensityBounds b;
		private final double claimedLow;
		private final double claimedHigh;

		Two(DensityFunctions.TwoArgumentSimpleFunction.Type type, DensityBounds a, DensityBounds b, double claimedLow, double claimedHigh) {
			this.type = type;
			this.a = a;
			this.b = b;
			this.claimedLow = claimedLow;
			this.claimedHigh = claimedHigh;
		}

		@Override
		void find(int y, int z) {
			a.find(y, z);
			b.find(y, z);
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

	private static final class One extends DensityBounds {
		private final boolean multiplies;
		private final DensityBounds a;
		private final double by;

		One(boolean multiplies, DensityBounds a, double by) {
			this.multiplies = multiplies;
			this.a = a;
			this.by = by;
		}

		@Override
		void find(int y, int z) {
			a.find(y, z);
			if (multiplies) {
				double first = a.low * by;
				double second = a.high * by;
				set(Math.min(first, second), Math.max(first, second));
			} else {
				set(a.low + by, a.high + by);
			}
		}
	}

	private static final class Mapped extends DensityBounds {
		private final DensityFunctions.Mapped.Type type;
		private final DensityBounds a;

		Mapped(DensityFunctions.Mapped.Type type, DensityBounds a) {
			this.type = type;
			this.a = a;
		}

		@Override
		void find(int y, int z) {
			a.find(y, z);
			switch (type) {
				case ABS, SQUARE -> {
					double first = Math.abs(a.low);
					double second = Math.abs(a.high);
					double near = a.low <= 0 && a.high >= 0 ? 0 : Math.min(first, second);
					double far = Math.max(first, second);
					set(type == DensityFunctions.Mapped.Type.ABS ? near : near * near,
							type == DensityFunctions.Mapped.Type.ABS ? far : far * far);
				}
				case CUBE -> set(a.low * a.low * a.low, a.high * a.high * a.high);
				case HALF_NEGATIVE -> set(a.low > 0 ? a.low : a.low * 0.5, a.high > 0 ? a.high : a.high * 0.5);
				case QUARTER_NEGATIVE -> set(a.low > 0 ? a.low : a.low * 0.25, a.high > 0 ? a.high : a.high * 0.25);
				case SQUEEZE -> set(squeeze(a.low) - SQUEEZING, squeeze(a.high) + SQUEEZING);
			}
		}

		private static double squeeze(double value) {
			double limited = Mth.clamp(value, -1.0, 1.0);
			return limited / 2.0 - limited * limited * limited / 24.0;
		}
	}

	private static final class Clamp extends DensityBounds {
		private final DensityBounds a;
		private final double from;
		private final double to;

		Clamp(DensityBounds a, double from, double to) {
			this.a = a;
			this.from = from;
			this.to = to;
		}

		@Override
		void find(int y, int z) {
			a.find(y, z);
			set(Mth.clamp(a.low, from, to), Mth.clamp(a.high, from, to));
		}
	}

	private static final class Choice extends DensityBounds {
		private final DensityBounds input;
		private final double from;
		private final double to;
		private final DensityBounds inside;
		private final DensityBounds outside;

		Choice(DensityBounds input, double from, double to, DensityBounds inside, DensityBounds outside) {
			this.input = input;
			this.from = from;
			this.to = to;
			this.inside = inside;
			this.outside = outside;
		}

		@Override
		void find(int y, int z) {
			input.find(y, z);
			boolean never = input.high < from || input.low >= to;
			boolean always = input.low >= from && input.high < to;
			if (!never) {
				inside.find(y, z);
			}
			if (!always) {
				outside.find(y, z);
			}
			if (never) {
				set(outside.low, outside.high);
			} else if (always) {
				set(inside.low, inside.high);
			} else {
				set(Math.min(inside.low, outside.low), Math.max(inside.high, outside.high));
			}
		}
	}
}
