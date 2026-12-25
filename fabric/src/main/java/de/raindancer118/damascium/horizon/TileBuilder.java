package de.raindancer118.damascium.horizon;

import de.raindancer118.damascium.engine.FarFaces;
import java.util.Arrays;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;
import java.util.stream.LongStream;
import net.minecraft.Util;

/** Finds the faces of tiles, on the threads that Minecraft has for work in the background. */
final class TileBuilder {
	/** The faces of a tile. Whoever gets one has to call {@link #release} when it needs them no more. */
	final class Built {
		final long tile;
		/** Null if there is nothing to see. */
		private final TileMesher mesher;

		private Built(long tile, TileMesher mesher) {
			this.tile = tile;
			this.mesher = mesher;
		}

		/** @return null if there are none */
		FarFaces solid() {
			return mesher == null || mesher.solid.count() == 0 ? null : mesher.solid;
		}

		FarFaces clear() {
			return mesher == null || mesher.clear.count() == 0 ? null : mesher.clear;
		}

		/** @return see {@link TileMesher#plants} */
		FarFaces plants() {
			return mesher == null || mesher.plants.count() == 0 ? null : mesher.plants;
		}

		void release() {
			if (mesher != null) {
				meshers.add(mesher);
			}
		}
	}

	private static final int WAIT_MILLIS = 100;

	private final TileKeeper keeper;
	/** For what nobody knows, or null to leave that out. */
	private final Sketch sketch;
	private final ConcurrentLinkedQueue<Built> finished = new ConcurrentLinkedQueue<>();
	private final ArrayBlockingQueue<TileMesher> meshers = new ArrayBlockingQueue<>(2 * TileKeeper.THREADS);
	private volatile Substances substances;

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

	/** Somebody gets the faces with {@link #next}. */
	void build(long tile, boolean staysInSections, int blendRadius) {
		keeper.now(data -> {
			boolean isOnItsWay = false;
			try {
				isOnItsWay = start(data, tile, staysInSections, blendRadius);
			} finally {
				if (!isOnItsWay) {
					finished.add(new Built(tile, null));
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
	private boolean start(TileData data, long tile, boolean staysInSections, int blendRadius) {
		var known = data.get(tile);
		var knownNeighbours = Arrays.stream(neighbours(tile)).mapToObj(data::get).toArray(Columns[]::new);
		if (needsSketch(known) || Arrays.stream(knownNeighbours).anyMatch(this::needsSketch)) {
			var missing = sketch.prepare(withNeighbours(tile));
			if (missing != null) {
				missing.thenRun(() -> build(tile, staysInSections, blendRadius));
				return true;
			}
		}
		var mesher = known == null && sketch == null ? null : take();
		if (mesher == null) {
			return false;
		}
		Util.backgroundExecutor().execute(() -> {
			Built built = null;
			try {
				var substances = this.substances;
				var columns = filled(tile, known, substances);
				var next = neighbours(tile);
				var neighbours = new Columns[next.length];
				Arrays.setAll(neighbours, i -> filled(next[i], knownNeighbours[i], substances));
				var looks = substances.new Looks();
				looks.open(tile, columns, neighbours, blendRadius);
				mesher.mesh(looks, columns, TileKey.level(tile), neighbours, staysInSections);
				built = new Built(tile, mesher);
			} finally {
				if (built == null) {
					meshers.add(mesher);
					built = new Built(tile, null);
				}
				finished.add(built);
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

	/** @return null if there is none right now */
	Built next() {
		return finished.poll();
	}
}
