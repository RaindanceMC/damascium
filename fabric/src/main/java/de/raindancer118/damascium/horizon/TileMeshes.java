package de.raindancer118.damascium.horizon;

import de.raindancer118.damascium.engine.FarTerrain;
import de.raindancer118.damascium.horizon.TileTree.State;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.Objects;
import java.util.function.LongPredicate;
import java.util.stream.Stream;

/** Which tiles are on the graphics card, and which are on their way there. Only for the render thread. */
final class TileMeshes {
	static final class Entry {
		State state = State.MISSING;
		/** Null if there are no such faces. */
		FarTerrain.Mesh solid;
		FarTerrain.Mesh clear;
		FarTerrain.Mesh plants;
		/** See {@link SharedRing#tell}. */
		int known;
		/** See {@link TileTree.Tiles#isInParts}. */
		boolean isInParts;
		private boolean isOnItsWay;
		/** The world has changed since. What is there gets drawn until the new one comes. */
		private boolean isOutdated = true;
		private long lastUsed;

		/** @return whether nothing was there, but may be now */
		boolean hasToLookAgain() {
			return state == State.NOTHING && isOutdated;
		}

		int faces() {
			return Stream.of(solid, clear, plants).filter(Objects::nonNull).mapToInt(FarTerrain.Mesh::faces).sum();
		}
	}

	/** So long a tile stays that nobody asks for. */
	private static final long PATIENCE_NANOS = 20_000_000_000L;

	private final FarTerrain terrain;
	private final Long2ObjectOpenHashMap<Entry> entries = new Long2ObjectOpenHashMap<>();
	private int onTheirWay;

	TileMeshes(FarTerrain terrain) {
		this.terrain = terrain;
	}

	Entry use(long tile, long now) {
		var entry = entries.get(tile);
		if (entry == null) {
			entry = new Entry();
			entries.put(tile, entry);
		}
		entry.lastUsed = now;
		return entry;
	}

	int onTheirWay() {
		return onTheirWay;
	}

	/** Somebody should build it once more, in another way. */
	void askAgain(long tile) {
		var entry = entries.get(tile);
		entry.isOutdated |= !entry.isOnItsWay;
	}

	/** @return whether somebody should build it now. From then on it counts as on its way */
	boolean ask(long tile) {
		var entry = entries.get(tile);
		if (entry == null || entry.isOnItsWay || !entry.isOutdated) {
			return false;
		}
		entry.isOnItsWay = true;
		entry.isOutdated = false;
		onTheirWay++;
		return true;
	}

	void take(TileBuilder.Built built) {
		onTheirWay--;
		var entry = entries.get(built.tile());
		if (entry == null) {
			built.free();
			return;
		}
		entry.isOnItsWay = false;
		remove(entry);
		entry.solid = add(built.solid(), false);
		entry.clear = add(built.clear(), false);
		entry.plants = add(built.plants(), true);
		entry.known = built.known();
		entry.isInParts = built.longest() <= TileKey.SIDE / Parts.ALONG;
		entry.state = entry.solid == null && entry.clear == null ? State.NOTHING : State.READY;
	}

	private FarTerrain.Mesh add(FarTerrain.Packed faces, boolean arePlants) {
		return faces == null ? null : terrain.add(faces, arePlants);
	}

	private void remove(Entry entry) {
		entry.solid = remove(entry.solid);
		entry.clear = remove(entry.clear);
		entry.plants = remove(entry.plants);
	}

	/** @return null */
	private FarTerrain.Mesh remove(FarTerrain.Mesh mesh) {
		if (mesh != null) {
			terrain.remove(mesh);
		}
		return null;
	}

	/**
	 * The world has changed there.
	 * @return whether that matters to anything that is here
	 */
	boolean changed(long tile) {
		var entry = entries.get(tile);
		if (entry == null) {
			return false;
		}
		entry.isOutdated = true;
		return true;
	}

	void allChanged() {
		entries.values().forEach(entry -> entry.isOutdated = true);
	}

	/**
	 * @param selected when somebody has last asked for everything that is drawn. Those stay, however long ago that was
	 * @param isFarAway whether nobody will ask for a tile again soon
	 */
	void tidy(long now, long selected, LongPredicate isFarAway) {
		var all = entries.long2ObjectEntrySet().fastIterator();
		while (all.hasNext()) {
			var next = all.next();
			var entry = next.getValue();
			if (!entry.isOnItsWay && entry.lastUsed < selected
					&& (now - entry.lastUsed > PATIENCE_NANOS || isFarAway.test(next.getLongKey()))) {
				remove(entry);
				all.remove();
			}
		}
	}

	void clear() {
		entries.values().forEach(this::remove);
		entries.clear();
	}
}
