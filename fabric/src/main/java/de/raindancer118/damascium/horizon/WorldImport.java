package de.raindancer118.damascium.horizon;

import de.raindancer118.damascium.WholeFile;
import de.raindancer118.damascium.horizon.TileData.Scanned;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Finds the chunks that a world of the player already has, so that it can be seen from the start. Each is read only once, and again after
 * it has changed while nobody was looking: Damascium was not there, distant land was off, or somebody went back to a backup. Only for one
 * thread.
 */
final class WorldImport implements Supply {
	/** The files of a world. */
	interface Source {
		Region open(int x, int z) throws IOException;
	}

	/** One of these files, for several threads. */
	interface Region extends AutoCloseable {
		/** @return for each chunk the second in which it was written, line after line */
		int[] times() throws IOException;

		/** @return empty if nobody has been there */
		Optional<CompoundTag> read(ChunkPos pos) throws IOException;

		@Override
		void close() throws IOException;
	}

	private static final Logger LOG = LoggerFactory.getLogger("Damascium");
	private static final Pattern FILE = Pattern.compile("r\\.(-?\\d{1,6})\\.(-?\\d{1,6})\\.mca");
	private static final int SIDE = RegionReader.SIDE;
	/** So many come at a time, those of one tile. */
	private static final int STEP = (TileKey.SIDE / ChunkScan.SIDE) * (TileKey.SIDE / ChunkScan.SIDE);
	/** Instead of a time, for chunks that nobody has read yet. */
	private static final int NEVER = -1;

	private record Place(int x, int z) {
		String name() {
			return x + "." + z;
		}

		double distance(ChunkPos place) {
			return Math.hypot((x + 0.5) * SIDE - place.x, (z + 0.5) * SIDE - place.z);
		}
	}

	/** A file, which stays open as long as somebody reads from it. */
	private static final class Visit {
		final Place place;
		final Region region;
		/** Of each chunk, when the game had written what is read now. */
		final int[] times;
		/** The same from the last visit. */
		final int[] before;
		/** Chunks that nobody has read yet, and one for whoever looks for more. */
		final AtomicInteger left = new AtomicInteger(1);

		Visit(Place place, Region region, int[] before) throws IOException {
			this.place = place;
			this.region = region;
			this.before = before;
			// Within the same second, the game may still write a chunk again
			long now = TimeUnit.MILLISECONDS.toSeconds(System.currentTimeMillis()) - 1;
			times = Arrays.stream(region.times()).map(time -> time >= now ? NEVER : time).toArray();
		}

		boolean hasChanged(int chunk) {
			return times[chunk] == NEVER || times[chunk] != before[chunk];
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
	private final Path memory;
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
	 * @param memory folder that remembers when the chunks had been written that were read
	 * @param reader knows what is in a chunk
	 */
	WorldImport(Path files, Path memory, Source source, Function<CompoundTag, Optional<Found>> reader) {
		this.files = files;
		this.memory = memory;
		this.source = source;
		this.reader = reader;
	}

	private void findPlaces() {
		places = new ArrayList<>();
		try (var all = Files.list(files)) {
			all.map(file -> FILE.matcher(file.getFileName().toString())).filter(name -> name.matches())
					.map(name -> new Place(Integer.parseInt(name.group(1)), Integer.parseInt(name.group(2)))).forEach(places::add);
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

	/** @param isKnown does not matter, a chunk may have changed since somebody has seen it */
	@Override
	public List<Chunk> next(ChunkPos player, Predicate<ChunkPos> isKnown) {
		var chunks = new ArrayList<Chunk>();
		if (isDone() || visit == null && !enter(player)) {
			return chunks;
		}
		var from = visit;
		while (next < SIDE * SIDE && chunks.isEmpty()) {
			for (int end = next + STEP; next < end; next++) {
				int x = everyOther(next);
				int z = everyOther(next >> 1);
				if (from.hasChanged(z * SIDE + x)) {
					from.left.incrementAndGet();
					chunks.add(scanner -> read(from, x, z, scanner));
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
			visit = visit(place);
			return true;
		} catch (IOException failure) {
			LOG.warn("Far away, {} is left out because it cannot be read", place, failure);
			return false;
		}
	}

	private Visit visit(Place place) throws IOException {
		var region = source.open(place.x, place.z);
		try {
			return new Visit(place, region, remembered(place));
		} catch (IOException | RuntimeException failure) {
			region.close();
			throw failure;
		}
	}

	private int[] remembered(Place place) throws IOException {
		var times = new int[SIDE * SIDE];
		Arrays.fill(times, NEVER);
		var file = memory.resolve(place.name());
		if (Files.exists(file)) {
			var bytes = ByteBuffer.wrap(Files.readAllBytes(file)).asIntBuffer();
			if (bytes.remaining() == times.length) {
				bytes.get(times);
			}
		}
		return times;
	}

	private void remember(Visit visit) throws IOException {
		var bytes = ByteBuffer.allocate(visit.times.length * Integer.BYTES);
		bytes.asIntBuffer().put(visit.times);
		WholeFile.write(memory.resolve(visit.place.name()), bytes.array());
	}

	/** On any thread. */
	private Optional<Scanned> read(Visit from, int x, int z, Function<Found, Scanned> scanner) {
		boolean isFine = false;
		try {
			var pos = new ChunkPos(from.place.x * SIDE + x, from.place.z * SIDE + z);
			var found = from.region.read(pos).flatMap(reader).map(scanner);
			isFine = true;
			return found;
		} catch (IOException damaged) {
			throw new UncheckedIOException(damaged);
		} finally {
			if (!isFine) {
				from.times[z * SIDE + x] = NEVER;
			}
			from.leave();
		}
	}

	@Override
	public void stored() {
		if (done.isEmpty()) {
			return;
		}
		try {
			for (var all : done) {
				if (!Arrays.equals(all.times, all.before)) {
					remember(all);
				}
			}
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
