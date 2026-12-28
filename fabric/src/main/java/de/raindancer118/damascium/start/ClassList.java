package de.raindancer118.damascium.start;

import de.raindancer118.damascium.ThreadPriority;
import de.raindancer118.damascium.platform.Transformer;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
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
	/** Milliseconds. Whoever has just come into a world still needs all cores. */
	private static final int AFTER_JOINING = 3_000;
	/** Milliseconds, so that a list takes about 20 seconds and the game gives 2 % of its time for it. */
	private static final int BETWEEN_CLASSES = 20;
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
		if (helpers > 0 && FETCHED.add(list) && areHelpersSafe()) {
			of(list).ifPresent(classes -> classes.fetch(helpers));
		}
	}

	/**
	 * What a player meets sooner or later: the first falling sand, the first chest, the first bee. Each of them holds up a frame by up to
	 * 30 ms otherwise. A single thread goes through them, behind everybody else. Where it may not, or where it would take a core from the
	 * game, the game does it itself, bit by bit.
	 */
	public static void fetchWhilePlaying() {
		if (!FETCHED.add("play")) {
			return;
		}
		Thread.ofPlatform().name("Damascium first times").daemon().start(() -> {
			ThreadPriority.stepBack();
			try {
				Thread.sleep(AFTER_JOINING);
				var classes = of("play");
				if (classes.isEmpty()) {
					return;
				}
				// With fewer cores nobody has loaded the tools, and this thread is one that must not do it
				if (Runtime.getRuntime().availableProcessors() >= 4 && areHelpersSafe()) {
					classes.get().loadRemaining();
				} else {
					classes.get().loadRemaining(Minecraft.getInstance());
				}
			} catch (InterruptedException nobodyNeedsThem) {
				// The game has ended
			}
		});
	}

	/** @return nothing in a development environment where the classes have other names, and none of the list exists */
	private static Optional<ClassList> of(String list) {
		var loader = ClassList.class.getClassLoader();
		var names = read(list);
		return loader.getResource(names.getFirst().replace('.', '/') + ".class") == null
				? Optional.empty()
				: Optional.of(new ClassList(names, loader));
	}

	/**
	 * Helpers need the tools to change a class. If the game were just loading one of them, both would wait for each other. So the thread of
	 * the game has to ask first, while there are no helpers yet.
	 * @return true if the tools are loaded and nobody else may load classes
	 */
	private static synchronized boolean areHelpersSafe() {
		if (guest == null) {
			guest = Transformer.guest();
			guest.ifPresentOrElse(name -> LOG.debug("Nobody helps with loading classes, {} may do so while mixins are applied", name),
					() -> new ClassList(read("first"), ClassList.class.getClassLoader()).loadRemaining());
		}
		return guest.isEmpty();
	}

	/** @return the names on a list, "first" are the tools of the transformer */
	public static List<String> read(String list) {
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
		while (next.get() < names.size()) {
			loadNext();
		}
	}

	/** On a thread that needs no proof to load a class. No frame has to wait for more than one of them. */
	void loadRemaining(Executor game) throws InterruptedException {
		while (next.get() < names.size()) {
			CompletableFuture.runAsync(this::loadNext, game).join();
			Thread.sleep(BETWEEN_CLASSES);
		}
	}

	private void loadNext() {
		int i = next.getAndIncrement();
		if (i >= names.size()) {
			return;
		}
		try {
			// Asking for constructors makes Java check the class as well, which it otherwise does at the first use
			Class.forName(names.get(i), false, loader).getDeclaredConstructors();
		} catch (ClassNotFoundException | LinkageError | RuntimeException ignored) {
			// Whoever really needs the class gets the same error, where it can be dealt with
		}
	}
}
