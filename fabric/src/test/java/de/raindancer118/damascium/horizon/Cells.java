package de.raindancer118.damascium.horizon;

import java.util.Random;

/**
 * A small world of numbers: 0 is air, 7 water, 8 snow that covers, 9 grass, 10 kelp in water, everything else solid. The light is random
 * where the sky gets to.
 */
final class Cells implements ChunkScan.Blocks, ChunkScan.Meaning {
	static final int WATER = 7;
	static final int SNOW = 8;
	static final int GRASS = 9;
	static final int KELP = 10;

	final int side;
	final int height;
	private final int[] states;
	private final int[] lights;

	Cells(int side, int height) {
		this.side = side;
		this.height = height;
		states = new int[side * side * height];
		lights = new int[states.length];
	}

	/** Hills with caves, overhangs, lakes and snow. */
	static Cells random(Random random, int side, int height) {
		var cells = new Cells(side, height);
		int ground = height / 3 + random.nextInt(1 + height / 3);
		double rough = random.nextDouble();
		for (int x = 0; x < side; x++) {
			for (int z = 0; z < side; z++) {
				int top = ground + (int) (rough * 5 * Math.sin(x * 0.7) * Math.cos(z * 0.5)) + random.nextInt(2);
				for (int y = 0; y < height; y++) {
					boolean isSolid = y < top ? random.nextInt(6) > 0 : random.nextInt(12) == 0;
					int state = isSolid ? 1 + random.nextInt(3) : y < ground - 2 && random.nextBoolean() ? WATER : 0;
					cells.set(x, y, z, state == 0 && y > 0 && random.nextInt(9) == 0 ? SNOW : state);
					cells.lights[cells.at(x, y, z)] = random.nextInt(3) > 0 ? random.nextInt(16) : random.nextInt(256);
				}
			}
		}
		return cells;
	}

	/** Puts plants into the air and into the water. */
	Cells grown(Random random) {
		for (int i = 0; i < states.length; i++) {
			if (states[i] % WATER == 0 && random.nextInt(4) == 0) {
				states[i] = states[i] == WATER ? KELP : GRASS;
			}
		}
		return this;
	}

	/** Makes whole boxes of the same block, so that there are long ways of nothing but rock or air. */
	Cells fillUp(Random random) {
		for (int box = 0; box < 6; box++) {
			int state = random.nextInt(4);
			int bottom = random.nextInt(height);
			int top = bottom + random.nextInt(height - bottom) + 1;
			int first = random.nextInt(side / 2);
			int last = side - random.nextInt(side / 2);
			for (int y = bottom; y < top; y++) {
				for (int column = 0; column < side * side; column++) {
					if (Math.min(column % side, column / side) >= first && Math.max(column % side, column / side) < last) {
						set(column % side, y, column / side, state);
					}
				}
			}
		}
		return this;
	}

	/** Takes the light of the sky from everything below some height, but not everywhere. */
	Cells darken(Random random) {
		int dark = random.nextInt(height + 1) * side * side;
		for (int i = 0; i < dark; i++) {
			lights[i] &= random.nextInt(400) == 0 ? 255 : 15;
		}
		return this;
	}

	/** Without water. */
	Cells dry() {
		for (int i = 0; i < states.length; i++) {
			states[i] = states[i] == WATER || states[i] == KELP ? 0 : states[i];
		}
		return this;
	}

	private int at(int x, int y, int z) {
		return (y * side + z) * side + x;
	}

	void set(int x, int y, int z, int state) {
		states[at(x, y, z)] = state;
	}

	void light(int x, int y, int z, int light) {
		lights[at(x, y, z)] = light;
	}

	void removeSky() {
		for (int i = 0; i < lights.length; i++) {
			lights[i] &= 15;
		}
	}

	@Override
	public int height() {
		return height;
	}

	@Override
	public int state(int x, int y, int z) {
		return states[at(x, y, z)];
	}

	@Override
	public int light(int x, int y, int z) {
		return lights[at(x, y, z)];
	}

	@Override
	public int biome(int x, int y, int z) {
		return 1000 + y;
	}

	@Override
	public boolean isSky(int section) {
		return false;
	}

	@Override
	public Substance substance(int state) {
		return switch (state) {
			case 0, GRASS -> Substance.NOTHING;
			case WATER, KELP -> Substance.CLEAR;
			case SNOW -> Substance.COVER;
			default -> Substance.SOLID;
		};
	}

	@Override
	public int look(int state) {
		return state == KELP ? WATER : state;
	}

	@Override
	public int plant(int state) {
		return state == GRASS || state == KELP ? state : 0;
	}

	@Override
	public int cover(int state) {
		return 1;
	}

	/** Columns with any runs, where nothing is left out. */
	static Columns columns(Random random, int side, int height) {
		var cells = random(random, side, height);
		var to = new Columns.Writer(side);
		for (int column = 0; column < side * side; column++) {
			int above = 0;
			for (int y = height - 1; y >= 0; y--) {
				int state = cells.state(column % side, y, column / side);
				if (state != 0 && state != SNOW) {
					boolean isOpen = above == 0 || above == WATER;
					boolean isWater = state == WATER;
					to.add(Run.of(y, y + 1, state, isOpen && !isWater ? random.nextInt(8) : 0, isOpen ? random.nextInt(256) : 0, 0,
							isWater));
				}
				above = state == SNOW ? 0 : state;
			}
			to.endColumn(random.nextInt(3));
		}
		return to.finish();
	}

	/** @return the same with plants at any place */
	static Columns grown(Columns columns, Random random, int height) {
		var same = new Columns.Writer(columns.side);
		var plants = new Columns.Writer(columns.side, true);
		for (int column = 0; column < columns.side * columns.side; column++) {
			same.copyColumn(columns, column);
			for (int y = height - 1; y >= 0; y--) {
				if (random.nextInt(3) == 0) {
					plants.add(Run.of(y, y + 1, GRASS + random.nextInt(2), 0, random.nextInt(3), 0, false));
				}
			}
			plants.endColumn(Columns.UNKNOWN);
		}
		return same.finish(plants.finish());
	}

	/** @return the same with other columns in a part of it, which begins at the column x and z */
	static Columns with(Columns all, int x, int z, Columns part) {
		var to = new Columns.Writer(all.side);
		for (int column = 0; column < all.side * all.side; column++) {
			int ownX = column % all.side - x;
			int ownZ = column / all.side - z;
			boolean isInPart = ownX >= 0 && ownX < part.side && ownZ >= 0 && ownZ < part.side;
			to.copyColumn(isInPart ? part : all, isInPart ? ownZ * part.side + ownX : column);
		}
		return to.finish();
	}

	/** @return the run that a cell belongs to, 0 for none */
	static long run(Columns columns, int x, int y, int z) {
		int column = z * columns.side + x;
		for (int i = columns.first(column); i < columns.end(column); i++) {
			if (Run.bottom(columns.run(i)) <= y && y < Run.top(columns.run(i))) {
				return columns.run(i);
			}
		}
		return 0;
	}
}
