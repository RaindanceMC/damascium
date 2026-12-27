package de.raindancer118.damascium.horizon;

import de.raindancer118.damascium.engine.FarFaces;
import de.raindancer118.damascium.engine.FarTerrain;
import java.util.Arrays;
import java.util.Objects;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;
import java.util.stream.LongStream;
import java.util.stream.Stream;
import net.minecraft.Util;

/** Finds the faces of tiles, on the threads that Minecraft has for work in the background. */
final class TileBuilder {
	/**
	 * The faces of a tile, ready for the graphics card. Whoever gets one has to {@link #free} what it does not give away.
	 *
	 * @param longest see {@link TileMesher#mesh}
	 * @param known see {@link Columns#knownCells}
	 * @param solid null if there are none, and so for the others
	 */
	record Built(long tile, int longest, int known, FarTerrain.Packed solid, FarTerrain.Packed clear, FarTerrain.Packed plants) {
		static Built nothing(long tile) {
			return new Built(tile, 1, 0, null, null, null);
		}

		private static Built of(long tile, int longest, Columns columns, TileMesher from) {
			return new Built(tile, longest, columns.knownCells(SharedRing.CELLS), packed(from.solid), packed(from.clear),
					packed(from.plants));
		}

		private static FarTerrain.Packed packed(FarFaces faces) {
			return faces.count() == 0 ? null : FarTerrain.pack(faces);
		}

		void free() {
			Stream.of(solid, clear, plants).filter(Objects::nonNull).forEach(FarTerrain.Packed::free);
		}
	}

	/** So many tiles are built at the same time. The other half of the processor is left to the game. */
	private static final int AT_ONCE = Math.max(2, Runtime.getRuntime().availableProcessors() / 2);
	private static final int WAIT_MILLIS = 100;

	private final TileKeeper keeper;
	/** For what nobody knows, or null to leave that out. */
	private final Sketch sketch;
	private final ConcurrentLinkedQueue<Built> finished = new ConcurrentLinkedQueue<>();
	private final ArrayBlockingQueue<TileMesher> meshers = new ArrayBlockingQueue<>(AT_ONCE);
	private volatile Substances substances;
	/** Whether nobody asks for {@link #next} any more. */
	private volatile boolean isClosed;

	/**
	 * @param keeper has the tiles
	 * @param sketch knows roughly what is missing in them, or null
	 */
	TileBuilder(TileKeeper keeper, Sketch sketch, Substances substances, boolean hasSky, int sea) {
		this.keeper = keeper;
		this.sketch = sketch;
		this.substances = substances;
		while (meshers.remainingCapacity() > 0) {
			meshers.add(new TileMesher(hasSky, sea));
		}
	}

	/** Blocks look different from now on. */
	void change(Substances substances) {
		this.substances = substances;
	}

	/**
	 * Somebody gets the faces with {@link #next}.
	 *
	 * @param longest see {@link TileMesher#mesh}
	 */
	void build(long tile, int longest, int blendRadius) {
		keeper.now(data -> {
			boolean isOnItsWay = false;
			try {
				isOnItsWay = start(data, tile, longest, blendRadius);
			} finally {
				if (!isOnItsWay) {
					finish(Built.nothing(tile));
				}
			}
		}, withNeighbours(tile));
	}

	private static long[] withNeighbours(long tile) {
		return LongStream.concat(LongStream.of(tile), Arrays.stream(neighbours(tile))).toArray();
	}

	/** @return those to the north, south, west and east */
	private static long[] neighbours(long tile) {
		int level = TileKey.level(tile);
		int x = TileKey.x(tile);
		int z = TileKey.z(tile);
		return new long[] {TileKey.of(level, x, z - 1), TileKey.of(level, x, z + 1), TileKey.of(level, x - 1, z),
			TileKey.of(level, x + 1, z)};
	}

	private boolean needsSketch(Columns known) {
		return sketch != null && (known == null || !Sketch.isComplete(known));
	}

	/** @return null if nothing is there */
	private Columns filled(long tile, Columns known, Substances substances) {
		return needsSketch(known) ? sketch.fill(tile, known, substances) : known;
	}

	/** @return whether there is something to find */
	private boolean start(TileData data, long tile, int longest, int blendRadius) {
		var known = data.get(tile);
		var knownNeighbours = Arrays.stream(neighbours(tile)).mapToObj(data::get).toArray(Columns[]::new);
		if (needsSketch(known) || Arrays.stream(knownNeighbours).anyMatch(this::needsSketch)) {
			var missing = sketch.prepare(withNeighbours(tile));
			if (missing != null) {
				missing.thenRun(() -> build(tile, longest, blendRadius));
				return true;
			}
		}
		var mesher = known == null && sketch == null ? null : take();
		if (mesher == null) {
			return false;
		}
		Util.backgroundExecutor().execute(() -> {
			var built = Built.nothing(tile);
			try {
				var substances = this.substances;
				var columns = filled(tile, known, substances);
				var next = neighbours(tile);
				var neighbours = new Columns[next.length];
				Arrays.setAll(neighbours, i -> filled(next[i], knownNeighbours[i], substances));
				var looks = substances.new Looks();
				looks.open(tile, columns, neighbours, blendRadius);
				mesher.mesh(looks, columns, TileKey.level(tile), neighbours, longest);
				built = Built.of(tile, longest, columns, mesher);
			} finally {
				meshers.add(mesher);
				finish(built);
			}
		});
		return true;
	}

	/** @return null if the world closes, since nobody gives any back then */
	private TileMesher take() {
		TileMesher mesher = null;
		try {
			while (mesher == null && !keeper.isClosing()) {
				mesher = meshers.poll(WAIT_MILLIS, TimeUnit.MILLISECONDS);
			}
		} catch (InterruptedException stop) {
			Thread.currentThread().interrupt();
		}
		return mesher;
	}

	private void finish(Built built) {
		finished.add(built);
		if (isClosed) {
			freeAll();
		}
	}

	/** @return null if there is none right now */
	Built next() {
		return finished.poll();
	}

	/** Afterwards nobody has to take what is still on its way. */
	void close() {
		isClosed = true;
		freeAll();
	}

	private void freeAll() {
		for (Built built; (built = next()) != null;) {
			built.free();
		}
	}
}
