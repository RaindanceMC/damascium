package de.raindancer118.damascium.horizon;

import de.raindancer118.damascium.ground.GuessedSurface;
import de.raindancer118.damascium.ground.TreeShape;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executor;
import java.util.function.IntFunction;
import java.util.function.Supplier;
import java.util.stream.LongStream;
import net.minecraft.core.QuartPos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Shows roughly what nobody has seen yet: how high the land is, where there is water and what grows there. That is known about a thousand
 * times sooner than the chunks themselves. Those replace it as soon as they are there, and it is never stored. See docs/proof/horizon.md,
 * 9.
 */
final class Sketch {
	/** What is known about a world before anybody makes it. Not for several threads at once. */
	interface Land {
		/** @return see {@link Sketch#place} */
		long at(int blockX, int blockZ);
	}

	/**
	 * What a biome looks like. Everything is a number of a block state.
	 *
	 * @param biome its number, for the colors
	 * @param top what the ground is covered with
	 * @param soil what is below that, also under shallow water
	 * @param rock what comes to light where it is steep
	 * @param bed what is under deep water
	 * @param trees all kinds that grow there
	 */
	record Ground(int biome, int top, int soil, int rock, int bed, List<Tree> trees) {
		/**
		 * @param chance from 0 to 1
		 * @return the tree in a square, or null if it has none
		 */
		Tree tree(float chance) {
			for (var tree : trees) {
				chance -= tree.share;
				if (chance < 0) {
					return tree;
				}
			}
			return null;
		}

		/** @return how many squares have a tree */
		float share() {
			float sum = 0;
			for (var tree : trees) {
				sum += tree.share;
			}
			return sum;
		}

		/** @return how many trees touch a cell, in the mean */
		float treesIn(int cell) {
			float sum = 0;
			for (var tree : trees) {
				float reach = cell + tree.shapes.getFirst().radius();
				sum += tree.share * reach * reach / (SPACING * SPACING);
			}
			return sum;
		}
	}

	/**
	 * What grows somewhere.
	 *
	 * @param share how many of the {@link #SPACING squares} have one, from 0 to 1. All kinds of a place together have at most 1
	 * @param shapes what they look like, one of them for each tree
	 */
	record Tree(int log, int leaves, float share, List<TreeShape> shapes) {
		/** @param chance from 0 to 1 */
		TreeShape shape(float chance) {
			return shapes.get((int) (chance * shapes.size()));
		}
	}

	/**
	 * @param snow what lies on everything where it is cold
	 * @param ice what is on the water there
	 * @param sea how high the water is above the floor of the world, in blocks
	 */
	record World(Supplier<Land> land, IntFunction<Ground> grounds, int water, int snow, int ice, int sea) {}

	/** A tree that stands somewhere, on ground that is so high above the floor of the world. */
	private record Planted(int x, int z, int base, Tree tree, TreeShape shape) {}

	/** Places on a grid and one more along each axis, so that everything between them is known. */
	private static final int SIDE = TileKey.SIDE + 1;
	/** Instead of a sheet if the generator of some mod cannot say. */
	private static final long[] NOWHERE = {};
	/** Tiles of this level and finer ones share places that are a chunk apart. */
	private static final int FINEST = 4;
	/** About 40 KB each. As many as somebody can see at once, and some more. */
	private static final int MOST_SHEETS = 400;
	private static final int FULL_LIGHT = 15;
	private static final int OPEN_SKY = FULL_LIGHT << 4;
	private static final int BELOW_LEAVES = 13 << 4;
	/** So deep there is no rock yet. */
	private static final int SOIL = 4;

	/** One tree may be in every square of so many blocks. None reaches farther than into the next one. */
	static final int SPACING = TreeShape.REACH;
	/** Up to this level every tree has a place of its own. Farther away one is smaller than a cell. */
	private static final int COARSEST_TREES = TreeShape.COARSEST;

	/** Little enough to stay before the last place. */
	private static final float EDGE = 1.0E-3F;

	private static final Logger LOG = LoggerFactory.getLogger("Damascium");

	private static final int GROUND = 13;
	private static final int SNOW = 12;

	private final World world;
	private final Executor executor;
	private final ConcurrentLinkedQueue<Land> lands = new ConcurrentLinkedQueue<>();
	/** The places for each tile of level {@link #FINEST} and above. Those that were used last are at the end. */
	private final Long2ObjectLinkedOpenHashMap<CompletableFuture<long[]>> sheets = new Long2ObjectLinkedOpenHashMap<>();

	Sketch(World world, Executor executor) {
		this.world = world;
		this.executor = executor;
	}

	/**
	 * @param height of the ground above the floor of the world, in blocks
	 * @param ground the number of a {@link Ground}
	 */
	static long place(int height, boolean isSnowy, int ground) {
		return height | (isSnowy ? 1 << SNOW : 0) | (long) ground << GROUND;
	}

	private static int height(long place) {
		return (int) place & Run.MOST_HEIGHT;
	}

	private Ground ground(long place) {
		return world.grounds.apply((int) (place >> GROUND));
	}

	private static long sheet(long tile) {
		while (TileKey.level(tile) < FINEST) {
			tile = TileKey.parent(tile);
		}
		return tile;
	}

	/** @return null if everything is ready to {@link #fill} these, otherwise what to wait for */
	CompletableFuture<?> prepare(long... tiles) {
		var missing = LongStream.of(tiles).map(Sketch::sheet).distinct().mapToObj(this::places).filter(places -> !places.isDone())
				.toArray(CompletableFuture[]::new);
		return missing.length == 0 ? null : CompletableFuture.allOf(missing);
	}

	private CompletableFuture<long[]> places(long sheet) {
		synchronized (sheets) {
			var places = sheets.getAndMoveToLast(sheet);
			if (places == null) {
				places = CompletableFuture.supplyAsync(() -> look(sheet), executor).exceptionally(failure -> {
					LOG.warn("Land that nobody has seen yet is left out", failure);
					return NOWHERE;
				});
				sheets.putAndMoveToLast(sheet, places);
				if (sheets.size() > MOST_SHEETS) {
					sheets.removeFirst();
				}
			}
			return places;
		}
	}

	private long[] look(long sheet) {
		var known = lands.poll();
		var land = known == null ? world.land.get() : known;
		int level = TileKey.level(sheet);
		// Coarse tiles have one place for each column, in its middle
		int middle = level == FINEST ? 0 : 1 << level - 1;
		var places = new long[SIDE * SIDE];
		for (int z = 0; z < SIDE; z++) {
			for (int x = 0; x < SIDE; x++) {
				places[z * SIDE + x] = land.at(((TileKey.x(sheet) * TileKey.SIDE + x) << level) + middle,
						((TileKey.z(sheet) * TileKey.SIDE + z) << level) + middle);
			}
		}
		lands.add(land);
		return places;
	}

	/**
	 * Adds what is missing.
	 *
	 * @param tile one of those that are {@link #prepare prepared}
	 * @param columns what is known about it, or null for nothing
	 */
	Columns fill(long tile, Columns columns, ChunkScan.Meaning meaning) {
		var known = columns == null ? Columns.unknown(TileKey.SIDE) : columns;
		if (isComplete(known)) {
			return known;
		}
		var places = places(sheet(tile)).join();
		if (places == NOWHERE) {
			return known;
		}
		var to = new Columns.Writer(TileKey.SIDE);
		var guess = TileKey.level(tile) > FINEST ? new Coarse(tile, places, meaning, to) : new Fine(tile, places, meaning, to);
		for (int z = 0; z < TileKey.SIDE; z++) {
			for (int x = 0; x < TileKey.SIDE; x++) {
				int column = z * TileKey.SIDE + x;
				if (known.isKnown(column)) {
					to.copyColumn(known, column);
				} else {
					guess.column(x, z);
				}
			}
		}
		return to.finish(known.plants);
	}

	static boolean isComplete(Columns columns) {
		for (int column = 0; column < columns.side * columns.side; column++) {
			if (!columns.isKnown(column)) {
				return false;
			}
		}
		return true;
	}

	/** Writes the columns of one tile. */
	private abstract class Guess {
		final int level;
		/** In blocks. */
		final int cell;
		final int firstX;
		final int firstZ;
		final long[] places;
		private final ChunkScan.Meaning meaning;
		private final Columns.Writer to;

		Guess(long tile, long[] places, ChunkScan.Meaning meaning, Columns.Writer to) {
			level = TileKey.level(tile);
			cell = 1 << level;
			firstX = TileKey.x(tile) * TileKey.SIDE << level;
			firstZ = TileKey.z(tile) * TileKey.SIDE << level;
			this.places = places;
			this.meaning = meaning;
			this.to = to;
		}

		abstract void column(int x, int z);

		/**
		 * Up to the first cell above the ground.
		 *
		 * @param light above it
		 * @param cover what lies on it
		 */
		private void solid(int top, int look, int soil, int rock, int light, int cover) {
			int deep = Math.max(0, top - Math.max(1, SOIL >> level));
			int below = look == soil ? deep : top - 1;
			add(below, top, look, light, cover);
			if (below > deep) {
				add(deep, below, soil, light, 0);
			}
			if (deep > 0) {
				add(0, deep, rock, light, 0);
			}
		}

		private void add(int bottom, int top, int look, int light, int cover) {
			to.add(Run.of(bottom, top, look, 0, light, cover, false));
		}

		/** For a place where every tree is smaller than a cell. */
		final void write(int height, long place, float chance, float which) {
			var ground = ground(place);
			float trees = height < world.sea ? 0 : ground.treesIn(cell);
			float share = 1 - (float) Math.exp(-trees);
			if (chance < share) {
				// Then the chance is random again
				var tree = ground.tree(chance / share * ground.share());
				write(height, place, tree, tree == null ? 0 : height + tree.shape(which).height(), 0, 0);
			} else {
				write(height, place, null, 0, 0, 0);
			}
		}

		/**
		 * @param crown where the leaves of the tree end, or 0 for none
		 * @param bare where they begin, or 0 if they go down to the ground
		 * @param log of the trunk, or 0 if it is not in this column
		 */
		final void write(int height, long place, Tree tree, int crown, int bare, int log) {
			var ground = ground(place);
			boolean isCold = (place >> SNOW & 1) != 0;
			int cover = isCold ? meaning.cover(world.snow) : 0;
			int top = Math.max(1, cells(height));
			int look = meaning.look(ground.top);
			int soil = meaning.look(ground.soil);
			int light = OPEN_SKY;
			if (crown > height) {
				int bottom = Math.max(top, bare >> level);
				int leaves = meaning.look(tree.leaves);
				if (cells(crown) > bottom) {
					add(bottom, cells(crown), leaves, light, cover);
					light = bottom > top ? BELOW_LEAVES : light;
					cover = 0;
				} else {
					look = leaves;
				}
				if (log != 0 && bottom > top) {
					add(top, bottom, meaning.look(log), light, 0);
				}
			}
			if (height < world.sea) {
				int surface = cells(world.sea);
				if (top < surface) {
					water(top, surface, isCold);
				}
				cover = 0;
				light = Math.max(1, FULL_LIGHT - (world.sea - height)) << 4;
				soil = world.sea - height > GuessedSurface.SHALLOW ? meaning.look(ground.bed) : soil;
				look = soil;
			}
			solid(top, look, soil, meaning.look(ground.rock), light, cover);
			to.endColumn(ground.biome);
		}

		private void water(int bottom, int surface, boolean isCold) {
			int drop = ((surface << level) - world.sea) / Run.dropStep(level);
			if (isCold) {
				boolean isClear = meaning.substance(world.ice) == Substance.CLEAR;
				to.add(Run.of(surface - 1, surface, meaning.look(world.ice), isClear ? drop : 0, OPEN_SKY, 0, isClear));
				surface--;
				drop = 0;
			}
			if (bottom < surface) {
				to.add(Run.of(bottom, surface, meaning.look(world.water), drop, OPEN_SKY, 0, true));
			}
		}

		/** @return how many of them reach so high. One that is filled in part counts, as in {@link TileMerger} */
		private int cells(int blocks) {
			return blocks + cell - 1 >> level;
		}
	}

	/** Has a place for each column. */
	private final class Coarse extends Guess {
		Coarse(long tile, long[] places, ChunkScan.Meaning meaning, Columns.Writer to) {
			super(tile, places, meaning, to);
		}

		@Override
		void column(int x, int z) {
			long place = places[z * SIDE + x];
			int blockX = firstX + x * cell;
			int blockZ = firstZ + z * cell;
			write(height(place), place, random(blockX, blockZ, 1), random(blockX, blockZ, 4));
		}
	}

	/** Has several columns between two places. */
	private final class Fine extends Guess {
		private static final int SIZE = 1 << FINEST;

		private final int sheetX;
		private final int sheetZ;
		/** The first square that may have a tree in this tile. */
		private final int firstTreeX;
		private final int firstTreeZ;
		private final int treesAcross;
		/** Null if they are smaller than a cell. */
		private final Planted[] trees;

		Fine(long tile, long[] places, ChunkScan.Meaning meaning, Columns.Writer to) {
			super(tile, places, meaning, to);
			sheetX = firstX & -TileKey.blocks(FINEST);
			sheetZ = firstZ & -TileKey.blocks(FINEST);
			firstTreeX = Math.floorDiv(firstX, SPACING) - 1;
			firstTreeZ = Math.floorDiv(firstZ, SPACING) - 1;
			treesAcross = Math.floorDiv(firstX + TileKey.SIDE * cell, SPACING) + 2 - firstTreeX + 1;
			trees = level > COARSEST_TREES ? null : new Planted[treesAcross * treesAcross];
			for (int i = 0; trees != null && i < trees.length; i++) {
				trees[i] = plant(firstTreeX + i % treesAcross, firstTreeZ + i / treesAcross);
			}
		}

		/** @return the tree in this square, or null */
		private Planted plant(int squareX, int squareZ) {
			int x = squareX * SPACING + (int) (random(squareX, squareZ, 5) * SPACING);
			int z = squareZ * SPACING + (int) (random(squareX, squareZ, 6) * SPACING);
			int base = height(x + 0.5F, z + 0.5F);
			var tree = base < world.sea ? null : ground(places[nearest(x, z, 0.5F, 0.5F)]).tree(random(squareX, squareZ, 1));
			return tree == null ? null : new Planted(x, z, base, tree, tree.shape(random(squareX, squareZ, 4)));
		}

		/** Evenly between the four places around. */
		private int height(float x, float z) {
			float inX = Math.clamp((x - sheetX) / SIZE, 0, TileKey.SIDE - EDGE);
			float inZ = Math.clamp((z - sheetZ) / SIZE, 0, TileKey.SIDE - EDGE);
			int first = (int) inZ * SIDE + (int) inX;
			float alongX = inX - (int) inX;
			float alongZ = inZ - (int) inZ;
			float north = Sketch.height(places[first]) * (1 - alongX) + Sketch.height(places[first + 1]) * alongX;
			float south = Sketch.height(places[first + SIDE]) * (1 - alongX) + Sketch.height(places[first + SIDE + 1]) * alongX;
			return Math.round(north * (1 - alongZ) + south * alongZ);
		}

		/** @return one of the four places around. With random numbers from 0 to 1, near ones come more often */
		private int nearest(float x, float z, float chanceX, float chanceZ) {
			int inX = Math.clamp((int) Math.floor((x - sheetX) / SIZE + chanceX), 0, SIDE - 1);
			int inZ = Math.clamp((int) Math.floor((z - sheetZ) / SIZE + chanceZ), 0, SIDE - 1);
			return inZ * SIDE + inX;
		}

		@Override
		void column(int x, int z) {
			int blockX = firstX + x * cell;
			int blockZ = firstZ + z * cell;
			float middleX = blockX + cell / 2F;
			float middleZ = blockZ + cell / 2F;
			int height = height(middleX, middleZ);
			// Biomes run into each other instead of meeting along straight lines, in patches as large as Minecraft's
			int patchX = QuartPos.fromBlock(blockX);
			int patchZ = QuartPos.fromBlock(blockZ);
			long place = places[nearest(middleX, middleZ, random(patchX, patchZ, 2), random(patchX, patchZ, 3))];
			if (trees == null) {
				write(height, place, random(blockX, blockZ, 1), random(blockX, blockZ, 4));
				return;
			}
			Planted highest = null;
			int crown = 0;
			int square = (Math.floorDiv(blockZ, SPACING) - firstTreeZ) * treesAcross + Math.floorDiv(blockX, SPACING) - firstTreeX;
			for (int near = 0; near < 9; near++) {
				var tree = trees[square + (near / 3 - 1) * treesAcross + near % 3 - 1];
				if (tree == null) {
					continue;
				}
				int top = tree.shape.top(level, blockX - tree.x, blockZ - tree.z);
				if (top > 0 && tree.base + top > crown) {
					highest = tree;
					crown = tree.base + top;
				}
			}
			if (highest == null) {
				write(height, place, null, 0, 0, 0);
				return;
			}
			int atX = blockX - highest.x;
			int atZ = blockZ - highest.z;
			int log = highest.shape.hasTrunk(level, atX, atZ) ? highest.tree.log : 0;
			write(height, place, highest.tree, crown, highest.base + highest.shape.bottom(level, atX, atZ), log);
		}
	}

	/** @return from 0 to 1, always the same for the same place */
	private static float random(int x, int z, int what) {
		long mixed = (x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL ^ what) * 0xD6E8FEB86659FD93L;
		return ((mixed ^ mixed >>> 32) * 0xD6E8FEB86659FD93L >>> 40) / (float) (1 << 24);
	}
}
