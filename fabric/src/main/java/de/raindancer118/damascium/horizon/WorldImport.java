package de.raindancer118.damascium.horizon;

import de.raindancer118.damascium.horizon.TileData.Scanned;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Finds the chunks that a world of the player already has, so that it can be seen from the start. Each file is looked through only once.
 * Only for one thread.
 */
final class WorldImport implements Supply {
	/** The files of a world. */
	interface Source {
		Region open(int x, int z) throws IOException;
	}

	/** One of these files, for several threads. */
	interface Region extends AutoCloseable {
		/** @return empty if nobody has been there */
		Optional<CompoundTag> read(ChunkPos pos) throws IOException;

		@Override
		void close() throws IOException;
	}

	private static final Logger LOG = LoggerFactory.getLogger("Damascium");
	private static final Pattern FILE = Pattern.compile("r\\.(-?\\d+)\\.(-?\\d+)\\.mca");
	private static final int SIDE = RegionReader.SIDE;
	/** So many come at a time, those of one tile. */
	private static final int STEP = (TileKey.SIDE / ChunkScan.SIDE) * (TileKey.SIDE / ChunkScan.SIDE);

	private record Place(int x, int z) {
		String name() {
			return x + " " + z;
		}

		double distance(ChunkPos place) {
			return Math.hypot((x + 0.5) * SIDE - place.x, (z + 0.5) * SIDE - place.z);
		}
	}

	/** A file, which stays open as long as somebody reads from it. */
	private static final class Visit {
		final Place place;
		final Region region;
		/** Chunks that nobody has read yet, and one for whoever looks for more. */
		final AtomicInteger left = new AtomicInteger(1);
		volatile boolean isAnyMissing;

		Visit(Place place, Region region) {
			this.place = place;
			this.region = region;
		}

		void leave() {
			if (left.decrementAndGet() == 0) {
				close();
			}
		}

		void close() {
			try {
				region.close();
			} catch (IOException failure) {
				LOG.warn("A file of the world stays open", failure);
			}
		}
	}

	private final Path files;
	private final Path list;
	private final Source source;
	private final Function<CompoundTag, Optional<Found>> reader;
	/** Null until somebody asks. */
	private List<Place> places;
	/** Looked through, but nobody has stored yet what was there. */
	private final List<Visit> done = new ArrayList<>();
	/** The one that is looked through right now, or null. */
	private Visit visit;
	private int next;

	/**
	 * @param files folder with the files of the world
	 * @param list remembers which ones are done
	 * @param reader knows what is in a chunk
	 */
	WorldImport(Path files, Path list, Source source, Function<CompoundTag, Optional<Found>> reader) {
		this.files = files;
		this.list = list;
		this.source = source;
		this.reader = reader;
	}

	private void findPlaces() {
		places = new ArrayList<>();
		try (var all = Files.list(files)) {
			var known = Files.exists(list) ? new HashSet<>(Files.readAllLines(list)) : new HashSet<String>();
			all.map(file -> FILE.matcher(file.getFileName().toString())).filter(name -> name.matches())
					.map(name -> new Place(Integer.parseInt(name.group(1)), Integer.parseInt(name.group(2))))
					.filter(found -> !known.contains(found.name())).forEach(places::add);
		} catch (NoSuchFileException newWorld) {
			// Nobody has been there yet
		} catch (IOException | RuntimeException failure) {
			LOG.warn("Only finds far terrain where the player goes, the world cannot be read", failure);
		}
	}

	@Override
	public boolean isDone() {
		if (places == null) {
			findPlaces();
		}
		if (next == SIDE * SIDE) {
			next = 0;
			done.add(visit);
			visit.leave();
			visit = null;
		}
		return visit == null && places.isEmpty();
	}

	@Override
	public List<Chunk> next(ChunkPos player, Predicate<ChunkPos> isKnown) {
		var chunks = new ArrayList<Chunk>();
		if (isDone() || visit == null && !enter(player)) {
			return chunks;
		}
		var from = visit;
		while (next < SIDE * SIDE && chunks.isEmpty()) {
			for (int end = next + STEP; next < end; next++) {
				var pos = new ChunkPos(from.place.x * SIDE + everyOther(next), from.place.z * SIDE + everyOther(next >> 1));
				if (!isKnown.test(pos)) {
					from.left.incrementAndGet();
					chunks.add(scanner -> read(from, pos, scanner));
				}
			}
		}
		return chunks;
	}

	/** @return a number of only the even bits. So chunks come in squares of any size, one tile after the other */
	private static int everyOther(int bits) {
		int number = 0;
		for (int bit = 0; 1 << bit < SIDE; bit++) {
			number |= bits >> bit & 1 << bit;
		}
		return number;
	}

	/**
	 * Opens the nearest file.
	 * @return whether that was possible
	 */
	private boolean enter(ChunkPos player) {
		var place = places.stream().min(Comparator.comparingDouble(any -> any.distance(player))).orElseThrow();
		places.remove(place);
		try {
			visit = new Visit(place, source.open(place.x, place.z));
			return true;
		} catch (IOException failure) {
			LOG.warn("Far away, {} is left out because it cannot be read", place, failure);
			return false;
		}
	}

	/** On any thread. */
	private Optional<Scanned> read(Visit from, ChunkPos pos, Function<Found, Scanned> scanner) {
		boolean isFine = false;
		try {
			var found = from.region.read(pos).flatMap(reader).map(scanner);
			isFine = true;
			return found;
		} catch (IOException damaged) {
			throw new UncheckedIOException(damaged);
		} finally {
			from.isAnyMissing |= !isFine;
			from.leave();
		}
	}

	@Override
	public void stored() {
		if (done.isEmpty()) {
			return;
		}
		try {
			Files.createDirectories(list.getParent());
			var names = done.stream().filter(all -> !all.isAnyMissing).map(all -> all.place.name()).toList();
			Files.write(list, names, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
		} catch (IOException failure) {
			LOG.warn("The world will be looked through again", failure);
		}
		done.clear();
	}

	@Override
	public void close() {
		if (visit != null) {
			visit.close();
			visit = null;
		}
	}
}
