package de.raindancer118.damascium.horizon;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/** Parts of a world that nobody may see from far away. */
public record HiddenPlaces(List<Place> places) {
	/** A circle around a block. */
	public record Place(String name, int x, int z, int radius) {
		private boolean touches(double west, double north, int size) {
			double alongX = Math.max(0, Math.max(west - x, x - (west + size - 1)));
			double alongZ = Math.max(0, Math.max(north - z, z - (north + size - 1)));
			return alongX * alongX + alongZ * alongZ <= (double) radius * radius;
		}
	}

	public static final HiddenPlaces NONE = new HiddenPlaces(List.of());

	public HiddenPlaces {
		places = List.copyOf(places);
	}

	boolean hasChunk(int x, int z) {
		return places.stream().anyMatch(place -> place.touches(x * (double) ChunkScan.SIDE, z * (double) ChunkScan.SIDE, ChunkScan.SIDE));
	}

	boolean touches(long tile) {
		int size = TileKey.blocks(TileKey.level(tile));
		return places.stream().anyMatch(place -> place.touches((double) TileKey.x(tile) * size, (double) TileKey.z(tile) * size, size));
	}

	/** @return the same for the same places, whatever their names and their order */
	String mark() {
		return places.stream().sorted(Comparator.comparingInt(Place::x).thenComparingInt(Place::z).thenComparingInt(Place::radius))
				.map(place -> place.x + "," + place.z + "," + place.radius).collect(Collectors.joining(";"));
	}
}
