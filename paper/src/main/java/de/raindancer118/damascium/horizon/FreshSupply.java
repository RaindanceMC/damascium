package de.raindancer118.damascium.horizon;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.world.level.ChunkPos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Begins anew whenever the server has written chunks. Paper tells no plugin when it stores one, but the files know when they were written.
 * So changes by other plugins count as well, and the thread of the server has nothing to do with it.
 */
final class FreshSupply implements Supply {
	private static final Logger LOG = LoggerFactory.getLogger("Damascium");
	private static final long PATIENCE_NANOS = TimeUnit.SECONDS.toNanos(Long.getLong("damascium.fresh", 60));

	private final Supplier<Supply> opener;
	private final Path files;
	private final BooleanSupplier isWanted;
	private final LongSupplier clock;
	private Supply current;
	/** When each file had been written before somebody began to read. */
	private Map<Path, Long> times;
	private long lastLook;
	/** Whether all that was found in the last round is safe. */
	private boolean isStored;

	/**
	 * @param opener finds only what has changed since the last one was {@link #stored}
	 * @param files folder with the files of the world
	 * @param isWanted whether anybody would look at it
	 * @param clock in nanoseconds
	 */
	FreshSupply(Supplier<Supply> opener, Path files, BooleanSupplier isWanted, LongSupplier clock) {
		this.opener = opener;
		this.files = files;
		this.isWanted = isWanted;
		this.clock = clock;
	}

	private void begin(Map<Path, Long> times) {
		this.times = times;
		lastLook = clock.getAsLong();
		isStored = false;
		current = opener.get();
	}

	private Map<Path, Long> times() {
		var times = new HashMap<Path, Long>();
		try (var all = Files.list(files)) {
			for (var file : (Iterable<Path>) all::iterator) {
				times.put(file, Files.getLastModifiedTime(file).toMillis());
			}
		} catch (NoSuchFileException newWorld) {
			// Nobody has been there yet, or the server has just removed an empty file
		} catch (IOException failure) {
			LOG.warn("Distant land only changes with the next start, the world cannot be read", failure);
		}
		return times;
	}

	@Override
	public boolean isDone() {
		if (current == null) {
			begin(times());
		}
		if (current.isDone() && isStored && clock.getAsLong() - lastLook > PATIENCE_NANOS && isWanted.getAsBoolean()) {
			lastLook = clock.getAsLong();
			var now = times();
			if (!now.equals(times)) {
				current.close();
				begin(now);
			}
		}
		return current.isDone();
	}

	@Override
	public List<Chunk> next(ChunkPos player, Predicate<ChunkPos> isKnown) {
		return isDone() ? List.of() : current.next(player, isKnown);
	}

	@Override
	public void stored() {
		if (current != null) {
			current.stored();
			isStored = current.isDone();
		}
	}

	@Override
	public void close() {
		if (current != null) {
			current.close();
		}
	}
}
