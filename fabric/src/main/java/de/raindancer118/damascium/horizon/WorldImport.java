package de.raindancer118.damascium.horizon;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Finds the chunks that a world of the player already has, so that it can be seen from the start. Each file is looked through only once. Only
 * for one thread.
 */
final class WorldImport implements Supply {
	/** The world on the disk. */
	interface Source {
		CompletableFuture<Optional<CompoundTag>> read(ChunkPos pos);

		/** Whether anybody still answers. */
		boolean isOpen();
	}

	private static final Logger LOG = LoggerFactory.getLogger("Damascium");
	private static final Pattern FILE = Pattern.compile("r\\.(-?\\d+)\\.(-?\\d+)\\.mca");
	/** Chunks along each axis of a file. */
	private static final int SIDE = 32;
	/** So many are read at a time. */
	private static final int STEP = 64;
	/** A world that closes meanwhile may never answer. */
	private static final int MOST_SECONDS = 10;

	private record Region(int x, int z) {
		String name() {
			return x + " " + z;
		}

		double distance(ChunkPos place) {
			return Math.hypot((x + 0.5) * SIDE - place.x, (z + 0.5) * SIDE - place.z);
		}
	}

	private final Path files;
	private final Path list;
	private final Source source;
	private final Function<CompoundTag, Optional<Found>> reader;
	/** Null until somebody asks. */
	private List<Region> regions;
	/** The one that is looked through right now. */
	private Region region;
	private int next;
	private boolean isAnyMissing;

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

	private void findRegions() {
		regions = new ArrayList<>();
		try (var all = Files.list(files)) {
			var done = Files.exists(list) ? new HashSet<>(Files.readAllLines(list)) : new HashSet<String>();
			all.map(file -> FILE.matcher(file.getFileName().toString())).filter(name -> name.matches())
					.map(name -> new Region(Integer.parseInt(name.group(1)), Integer.parseInt(name.group(2))))
					.filter(found -> !done.contains(found.name())).forEach(regions::add);
		} catch (NoSuchFileException newWorld) {
			// Nobody has been there yet
		} catch (IOException | RuntimeException failure) {
			LOG.warn("Only finds far terrain where the player goes, the world cannot be read", failure);
		}
	}

	@Override
	public boolean isDone() {
		if (regions == null) {
			findRegions();
		}
		return region == null && regions.isEmpty() || !source.isOpen();
	}

	@Override
	public List<Chunk> next(ChunkPos player, Predicate<ChunkPos> isKnown) {
		if (region == null) {
			region = regions.stream().min(Comparator.comparingDouble(any -> any.distance(player))).orElseThrow();
			regions.remove(region);
			next = 0;
			isAnyMissing = false;
		}
		var reading = new ArrayList<CompletableFuture<Optional<CompoundTag>>>();
		for (; next < SIDE * SIDE && reading.size() < STEP; next++) {
			var pos = new ChunkPos(region.x * SIDE + next % SIDE, region.z * SIDE + next / SIDE);
			if (!isKnown.test(pos)) {
				reading.add(source.read(pos).orTimeout(MOST_SECONDS, TimeUnit.SECONDS));
			}
		}
		var chunks = new ArrayList<Chunk>();
		for (var chunk : reading) {
			try {
				chunk.join().ifPresent(tag -> chunks.add(() -> reader.apply(tag)));
			} catch (CompletionException damaged) {
				isAnyMissing = true;
			}
		}
		if (next == SIDE * SIDE) {
			finish();
		}
		return chunks;
	}

	private void finish() {
		try {
			if (!isAnyMissing) {
				Files.createDirectories(list.getParent());
				Files.writeString(list, region.name() + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
			}
		} catch (IOException failure) {
			LOG.warn("The world will be looked through again", failure);
		}
		region = null;
	}
}
