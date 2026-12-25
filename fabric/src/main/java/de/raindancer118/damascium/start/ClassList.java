package de.raindancer118.damascium.start;

import de.raindancer118.damascium.platform.Transformer;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Loads classes ahead of the thread that needs them. Half of the start is one thread that waits for class after class to be read, changed
 * by mixins and checked. Which ones it needs is always the same, so helpers go through a list of them. No code of a class runs before the
 * game itself uses it for the first time. Theorem 3 of docs/proof/start.md.
 */
public final class ClassList {
	private static final Logger LOG = LoggerFactory.getLogger("Damascium");
	private static final int MAX_HELPERS = 3;
	private static final Set<String> FETCHED = ConcurrentHashMap.newKeySet();
	/** What {@link Transformer#guest} says, null before the first question. */
	private static Optional<String> guest;

	private final List<String> names;
	private final ClassLoader loader;
	private final AtomicInteger next = new AtomicInteger();

	ClassList(List<String> names, ClassLoader loader) {
		this.names = names;
		this.loader = loader;
	}

	/**
	 * Does something only the first time for each list.
	 *
	 * @param list the name of a file that tools/classes.py has written
	 */
	public static void fetch(String list) {
		int helpers = Math.min(MAX_HELPERS, Runtime.getRuntime().availableProcessors() / 2 - 1);
		if (helpers < 1 || !FETCHED.add(list)) {
			return;
		}
		var loader = ClassList.class.getClassLoader();
		var names = read(list);
		// In a development environment the classes have other names, and none of the list exists
		if (loader.getResource(names.getFirst().replace('.', '/') + ".class") != null && isLoadingSafe()) {
			// Helpers need these to change a class. If the game were just loading one of them, both could wait for each other.
			new ClassList(read("first"), loader).loadRemaining();
			new ClassList(names, loader).fetch(helpers);
		}
	}

	private static synchronized boolean isLoadingSafe() {
		if (guest == null) {
			guest = Transformer.guest();
			guest.ifPresent(name -> LOG.debug("Nobody helps with loading classes, {} may do so while mixins are applied", name));
		}
		return guest.isEmpty();
	}

	private static List<String> read(String list) {
		try (var in = ClassList.class.getResourceAsStream("/damascium/" + list + ".classes")) {
			return new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)).lines().toList();
		} catch (IOException broken) {
			throw new UncheckedIOException(broken);
		}
	}

	List<Thread> fetch(int helpers) {
		return IntStream.range(0, helpers)
				.mapToObj(i -> Thread.ofPlatform().name("Damascium classes " + i).daemon().start(this::loadRemaining))
				.toList();
	}

	private void loadRemaining() {
		for (int i = next.getAndIncrement(); i < names.size(); i = next.getAndIncrement()) {
			try {
				// Asking for constructors makes Java check the class as well, which it otherwise does at the first use
				Class.forName(names.get(i), false, loader).getDeclaredConstructors();
			} catch (ClassNotFoundException | LinkageError | RuntimeException ignored) {
				// Whoever really needs the class gets the same error, where it can be dealt with
			}
		}
	}
}
