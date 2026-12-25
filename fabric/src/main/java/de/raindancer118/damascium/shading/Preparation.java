package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL11C.*;
import static org.lwjgl.opengl.GL41C.GL_NUM_PROGRAM_BINARY_FORMATS;

import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.platform.Platform;
import de.raindancer118.damascium.shaders.ShaderPack;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Compiles the programs of packs before anybody needs them and keeps them on disk, for all dimensions: first the chosen pack, then those
 * that the player marked. Goes on between two worlds and never during one.
 */
public final class Preparation {
	/** How far a pack is. The total is 0 while it is not known yet. */
	public record Progress(Stage stage, int done, int total) {}

	public enum Stage {
		WAITING, WORKING, READY, BROKEN
	}

	private static final Logger LOG = LoggerFactory.getLogger("Damascium");
	private static final List<String> DIMENSIONS = List.of("minecraft:overworld", "minecraft:the_nether", "minecraft:the_end");
	/** The answer of the check for a pack whose programs are all on disk. */
	private static final String ALREADY = "";
	/** At the end of the state in the list of a pack that does not run with this driver. */
	static final String REFUSED = " refused";

	/** The packs in line, without the {@link #current} one. */
	private static final Set<String> WAITING = new LinkedHashSet<>();
	private static final Map<String, Progress> PROGRESS = new HashMap<>();
	/** The pack that is being worked on, null for none. */
	private static Preparation current;

	private final long start = System.nanoTime();
	private final String name;
	private final boolean isDistant = Distance.isDrawn();
	private final Linker linker = new Linker(PackConfig.cache());
	private final Shading.Opening opening;
	/** The first line that the list of these programs is going to have, or {@link #ALREADY} or {@link #REFUSED} if it is on disk. */
	private final CompletableFuture<String> check;
	/** The missing programs of each dimension, without those of the ones before it. The place of the player comes first. */
	private CompletableFuture<List<List<Linker.Job>>> translation;
	/** All programs of each dimension, also those that several of them share. */
	private final Map<String, Set<String>> files = new LinkedHashMap<>();
	/** The programs that are on their way, by dimension like the {@link #translation}. Null until that is done. */
	private List<Linking> parts;

	private Preparation(String name) {
		this.name = name;
		opening = Shading.opening(name, Set.of());
		// Programs also depend on who translates them, on the driver and on whether the terrain takes part
		var maker = String.join(" ", Platform.version(), String.valueOf(Shading.terrainInputs() != null), glGetString(GL_RENDERER),
				glGetString(GL_VERSION));
		check = CompletableFuture.supplyAsync(() -> check(maker));
	}

	/** Puts the chosen pack in line and then the marked ones, or nothing if the player does not want that. */
	public static void start() {
		WAITING.clear();
		PROGRESS.clear();
		cancel();
		if (!Shading.selected().isEmpty()) {
			add(Shading.selected());
		}
		PackConfig.prepared().forEach(Preparation::add);
	}

	/** Also for a pack that has changed. */
	static void add(String name) {
		if (!Settings.get().prepareShaders || !Shading.canDraw() || glGetInteger(GL_NUM_PROGRAM_BINARY_FORMATS) == 0) {
			return;
		}
		remove(name);
		WAITING.add(name);
		PROGRESS.put(name, new Progress(Stage.WAITING, 0, 0));
	}

	static void remove(String name) {
		WAITING.remove(name);
		PROGRESS.remove(name);
		if (current != null && current.name.equals(name)) {
			cancel();
		}
	}

	private static void cancel() {
		if (current != null) {
			current.delete();
			current = null;
		}
	}

	/** The game loads its shaders anew, and a translation looks at them. */
	static void forget() {
		if (current != null && current.translation != null && current.parts == null) {
			add(current.name);
		}
	}

	/** @return null for a pack that nobody asked for */
	public static Progress of(String name) {
		return PROGRESS.get(name);
	}

	/** Whether the chosen pack still misses programs for the place where the player was last. That is worth a longer loading screen. */
	public static boolean holdsUp() {
		return current != null && current.name.equals(Shading.selected()) && current.isNeeded() || WAITING.contains(Shading.selected());
	}

	private boolean isNeeded() {
		return !check.isDone() || !isKnown() && (parts == null || parts.getFirst().done() < parts.getFirst().total());
	}

	/** How far the programs are that {@link #holdsUp} is about. */
	public static Progress first() {
		var part = current == null || current.parts == null ? null : current.parts.getFirst();
		return part == null ? new Progress(Stage.WORKING, 0, 0) : new Progress(Stage.WORKING, part.done(), part.total());
	}

	/**
	 * Does a part of the work, only between two worlds.
	 *
	 * @param until when to stop, some of {@link System#nanoTime}
	 * @param most how many programs the driver may work on at the same time. It finishes them even if a world begins in the meantime.
	 */
	public static void advance(long until, int most) {
		while (current != null || !WAITING.isEmpty()) {
			if (current != null && current.isDistant != Distance.isDrawn()) {
				add(current.name);
			}
			if (current == null) {
				// Whoever opens a world next will want the chosen one
				var name = WAITING.contains(Shading.selected()) ? Shading.selected() : WAITING.iterator().next();
				WAITING.remove(name);
				current = new Preparation(name);
			}
			var stage = current.step(until, most);
			var parts = current.parts == null ? List.<Linking>of() : current.parts;
			PROGRESS.put(current.name,
					new Progress(stage, parts.stream().mapToInt(Linking::done).sum(), parts.stream().mapToInt(Linking::total).sum()));
			if (stage == Stage.WORKING) {
				return;
			}
			cancel();
		}
	}

	/**
	 * Looks for the programs on disk, on any thread.
	 * @param maker what the programs depend on besides the pack
	 */
	private String check(String maker) {
		try (var pack = opening.open()) {
			var state = pack.hash() + " " + maker;
			var kept = Prepared.read(PackConfig.cache(), name, state);
			if (kept != null) {
				linker.keep(kept);
				return ALREADY;
			}
			kept = Prepared.read(PackConfig.cache(), name, state + REFUSED);
			if (kept != null) {
				linker.keep(kept);
				return REFUSED;
			}
			return state;
		} catch (IOException broken) {
			throw new UncheckedIOException(broken);
		}
	}

	/** Translates all dimensions, on any thread. */
	private List<List<Linker.Job>> translate() {
		try (var pack = opening.open()) {
			var dimensions = new LinkedHashSet<>(List.of(Shading.lastDimension()));
			dimensions.addAll(DIMENSIONS);
			var folders = new HashMap<String, String>();
			var known = new HashSet<String>();
			var missing = new ArrayList<List<Linker.Job>>();
			for (var dimension : dimensions) {
				var same = folders.putIfAbsent(pack.folder(dimension), dimension);
				if (same != null) {
					files.put(dimension, files.get(same));
					continue;
				}
				var all = new LinkedHashSet<String>();
				files.put(dimension, all);
				missing.add(missing(pack, dimension, all, known));
			}
			return missing;
		} catch (IOException broken) {
			throw new UncheckedIOException(broken);
		}
	}

	/**
	 * @param all gets the files of all programs of the dimension
	 * @param known those of the dimensions before it, gets these as well
	 * @return the programs that are neither known nor on disk
	 */
	private List<Linker.Job> missing(ShaderPack pack, String dimension, Set<String> all, Set<String> known) throws IOException {
		var pipeline = Pipeline.translate(pack, pack.dimension(dimension));
		var jobs = new ArrayList<Linker.Job>();
		for (var job : pipeline.programs.jobs()) {
			var file = linker.file(job);
			all.add(file);
			if (known.add(file) && !linker.isKept(file)) {
				jobs.add(job);
			}
		}
		pipeline.delete();
		return jobs;
	}

	/** Whether there is nothing to do because it was done before. */
	private boolean isKnown() {
		return !check.isCompletedExceptionally() && (check.join().equals(ALREADY) || check.join().equals(REFUSED));
	}

	/** Does a part of the work for this pack. */
	private Stage step(long until, int most) {
		try {
			if (!check.isDone()) {
				return Stage.WORKING;
			}
			if (check.join().equals(ALREADY)) {
				LOG.info("The shaders of {} were prepared before, checked in {} ms", name, millis());
				return Stage.READY;
			}
			if (check.join().equals(REFUSED)) {
				LOG.warn("The driver has refused shaders of {} before", name);
				return Stage.BROKEN;
			}
			if (!isTranslated()) {
				return Stage.WORKING;
			}
			if (parts == null) {
				parts = translation.join().stream().map(jobs -> new Linking(linker, jobs)).toList();
			}
			for (var part : parts) {
				if (!part.advance(until, most)) {
					return Stage.WORKING;
				}
			}
			return finish();
		} catch (IOException | RuntimeException failure) {
			var cause = failure instanceof CompletionException ? failure.getCause() : failure;
			LOG.error("Cannot prepare the shaders of {}", name, cause);
			return Stage.BROKEN;
		}
	}

	/** Begins with the translation if nobody has. */
	private boolean isTranslated() {
		if (translation == null) {
			if (Minecraft.getInstance().gameRenderer.getShader("particle") == null) {
				// There is a program for each shader of the game, and they are not loaded yet
				return false;
			}
			translation = CompletableFuture.supplyAsync(this::translate);
		}
		return translation.isDone();
	}

	/** Notes down what is on disk now, and which programs the driver has refused. */
	private Stage finish() throws IOException {
		var stage = Stage.READY;
		for (var part : parts) {
			for (int i = 0; i < part.total(); i++) {
				if (part.refused[i] != null) {
					LOG.error("Cannot prepare a shader of {}", name, part.refused[i]);
					// The pack does not run without it anyway, so there is no point in trying it again at every start
					var file = linker.file(part.jobs.get(i));
					files.values().forEach(names -> names.remove(file));
					stage = Stage.BROKEN;
				}
			}
		}
		Prepared.write(PackConfig.cache(), name, stage == Stage.BROKEN ? check.join() + REFUSED : check.join(), files);
		var all = new HashSet<String>();
		files.values().forEach(all::addAll);
		linker.keep(all);
		LOG.info("Prepared the shaders of {} in {} ms: {} programs, {} of them compiled", name, millis(), all.size(), linker.compiled);
		return stage;
	}

	private long millis() {
		return (System.nanoTime() - start) / 1_000_000;
	}

	private void delete() {
		if (parts != null) {
			parts.forEach(Linking::delete);
		}
	}
}
