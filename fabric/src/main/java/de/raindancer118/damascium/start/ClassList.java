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
 * Half of the start is one thread waiting for class after class to be read, changed by mixins and checked. Which ones it will want is
 * always the same, so others fetch them ahead of it. Nothing of a class runs before the game itself uses it for the first time.
 */
public final class ClassList {
	private static final Logger LOG = LoggerFactory.getLogger("Damascium");
	private static final Set<String> FETCHED = ConcurrentHashMap.newKeySet();
	/** Null until somebody has looked. */
	private static Optional<String> guest;

	private final List<String> names;
	private final ClassLoader loader;
	private final AtomicInteger next = new AtomicInteger();

	ClassList(List<String> names, ClassLoader loader) {
		this.names = names;
		this.loader = loader;
	}

	/** Lists come from tools/classes.py. Only the first time does something. */
	public static void fetch(String list) {
		int helpers = Math.min(3, Runtime.getRuntime().availableProcessors() / 2 - 1);
		if (helpers < 1 || !FETCHED.add(list)) {
			return;
		}
		var loader = ClassList.class.getClassLoader();
		var names = read(list);
		// With other names than in a finished game none of them exists
		if (loader.getResource(names.getFirst().replace('.', '/') + ".class") != null && isAlone()) {
			// A helper that changes a class with these must not find one of them locked by somebody who waits for the helper
			new ClassList(read("first"), loader).work();
			new ClassList(names, loader).fetch(helpers);
		}
	}

	private static synchronized boolean isAlone() {
		if (guest == null) {
			guest = Transformer.guest();
			guest.ifPresent(name -> LOG.info("Nobody helps with loading classes, {} may do so while mixins are applied", name));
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
		return IntStream.range(0, helpers).mapToObj(i -> Thread.ofPlatform().name("Damascium classes " + i).daemon().start(this::work))
				.toList();
	}

	private void work() {
		for (int i = next.getAndIncrement(); i < names.size(); i = next.getAndIncrement()) {
			try {
				// Asking for constructors makes Java check the class as well, which it otherwise does at the first use
				Class.forName(names.get(i), false, loader).getDeclaredConstructors();
			} catch (ClassNotFoundException | LinkageError | RuntimeException notHere) {
				// Whoever really needs it gets the same error where it can be dealt with
			}
		}
	}
}
