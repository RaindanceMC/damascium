package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL11C.*;

import de.raindancer118.damascium.platform.Platform;
import de.raindancer118.damascium.shaders.Dimension;
import de.raindancer118.damascium.shaders.PackException;
import de.raindancer118.damascium.shaders.ShaderPack;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Compiles all programs of the chosen pack while the game starts and keeps them on disk, so that no dimension has to wait for them later.
 * The work is cut into steps, one for each frame of the loading screen.
 */
public final class Preparation implements Linker.Collector {
	private record Work(Linker.Batch program, Linker.Job job) {
	}

	private static final Logger LOG = LoggerFactory.getLogger("Damascium");
	private static final List<String> DIMENSIONS = List.of("minecraft:overworld", "minecraft:the_nether", "minecraft:the_end");
	/** How long one step may take if there is more to do */
	private static final long STEP = 8_000_000;

	private final long start = System.nanoTime();
	private final Linker linker = new Linker(Shading.cache());
	private Runnable frame;
	private final ShaderPack pack;
	private final String state;
	/** Reads the sources of all dimensions one after the other. */
	private final Deque<CompletableFuture<Dimension>> dimensions = new ArrayDeque<>();
	/** By their file */
	private final Map<String, Linker.Job> jobs = new LinkedHashMap<>();
	private final Set<String> broken = new LinkedHashSet<>();
	private List<Linker.Job> missing;
	/** What the driver is busy with */
	private final List<Work> compiling = new ArrayList<>();
	private int begun;
	private int done;
	private long lastPause = System.nanoTime();
	private long longest;

	private Preparation(ShaderPack pack) throws IOException {
		this.pack = pack;
		// Programs also depend on who translates them, on the driver and on whether the terrain takes part
		state = String.join(" ", pack.hash(), Platform.version(), String.valueOf(Shading.terrainInputs() != null), glGetString(GL_RENDERER), glGetString(GL_VERSION));
	}

	/** To be called once when the resources of the game and the {@link TerrainPasses.Inputs} are there. @return null if there is nothing to do */
	public static Preparation start() {
		if (Shading.selected().isEmpty() || !Shading.canDraw()) {
			return null;
		}
		ShaderPack pack = null;
		try {
			long start = System.nanoTime();
			pack = Shading.open(Shading.selected());
			var preparation = new Preparation(pack);
			var files = Prepared.read(Shading.cache(), preparation.state);
			if (files == null && preparation.linker.keeps()) {
				preparation.readDimensions();
				return preparation;
			}
			if (files != null) {
				preparation.linker.keep(files);
				LOG.info("Shaders of {} were prepared before, checked in {} ms", Shading.selected(), (System.nanoTime() - start) / 1000000);
			}
		} catch (IOException | RuntimeException failure) {
			LOG.error("Cannot prepare the shaders of {}", Shading.selected(), failure);
		}
		if (pack != null) {
			pack.close();
		}
		return null;
	}

	private void readDimensions() {
		var folders = new LinkedHashMap<String, String>();
		DIMENSIONS.forEach(dimension -> folders.putIfAbsent(pack.folder(dimension), dimension));
		CompletableFuture<Dimension> before = CompletableFuture.completedFuture(null);
		for (var dimension : folders.values()) {
			before = before.thenApplyAsync(any -> pack.dimension(dimension));
			dimensions.add(before);
		}
	}

	/** @return how many programs there are to compile, 0 while that is not known yet */
	public int total() {
		return missing == null ? 0 : missing.size();
	}

	public int done() {
		return done;
	}

	/**
	 * Does a part of the work.
	 *
	 * @param frame lets the window go on for a frame in the middle of it, without calling this again
	 * @return false once everything is done, or if it failed
	 */
	public boolean step(Runnable frame) {
		this.frame = frame;
		lastPause = System.nanoTime();
		try {
			if (!dimensions.isEmpty()) {
				if (dimensions.peek().isDone()) {
					collect(dimensions.poll().join());
				}
			} else if (missing == null) {
				missing = jobs.entrySet().stream().filter(job -> !linker.isKept(job.getKey())).map(Map.Entry::getValue).toList();
			} else if (done < missing.size()) {
				compile();
			} else {
				finish();
				return false;
			}
		} catch (IOException | RuntimeException failure) {
			LOG.error("Cannot prepare the shaders of {}", Shading.selected(), failure instanceof CompletionException ? failure.getCause() : failure);
			close();
			return false;
		}
		longest = Math.max(longest, System.nanoTime() - lastPause);
		return true;
	}

	/** A pipeline knows best which programs it needs. */
	private void collect(Dimension dimension) throws IOException {
		new Pipeline(pack, dimension, new Linker(Shading.cache(), this)).delete();
	}

	@Override
	public void add(List<Linker.Job> wanted) {
		wanted.forEach(job -> jobs.putIfAbsent(linker.file(job), job));
	}

	@Override
	public void await(CompletableFuture<?> translation) {
		while (!translation.isDone()) {
			longest = Math.max(longest, System.nanoTime() - lastPause);
			frame.run();
			lastPause = System.nanoTime();
		}
	}

	private void compile() {
		// Without an answer whether a program is ready, waiting for one at a time is all that is left
		boolean asks = linker.tellsProgress();
		while (begun < missing.size() && hasTime() && (asks || compiling.isEmpty())) {
			var job = missing.get(begun++);
			compiling.add(new Work(linker.begin(List.of(job)), job));
		}
		for (var each = compiling.iterator(); each.hasNext() && (hasTime() || !asks);) {
			var work = each.next();
			if (!asks || work.program.isReady(0)) {
				each.remove();
				finish(work);
				done++;
			}
		}
	}

	private boolean hasTime() {
		return System.nanoTime() - lastPause < STEP;
	}

	private void finish(Work work) {
		try {
			work.program.finish(0);
		} catch (PackException refused) {
			broken.add(linker.file(work.job));
			LOG.error("Cannot prepare a shader of {}", Shading.selected(), refused);
		}
		delete(work);
	}

	private static void delete(Work work) {
		work.program.deleteShaders();
		work.program.deletePrograms();
	}

	private void finish() throws IOException {
		var files = new LinkedHashSet<>(jobs.keySet());
		// The pack does not run with them anyway, so there is no point in trying again at every start
		files.removeAll(broken);
		Prepared.write(Shading.cache(), state, files);
		linker.keep(files);
		close();
		LOG.info("Prepared the shaders of {} in {} ms: {} programs, {} of them compiled, longest pause {} ms", Shading.selected(), (System.nanoTime() - start) / 1000000,
			jobs.size(), linker.compiled, longest / 1000000);
	}

	private void close() {
		compiling.forEach(Preparation::delete);
		compiling.clear();
		// Somebody may still be reading in it
		CompletableFuture.allOf(dimensions.toArray(CompletableFuture[]::new)).whenComplete((any, failure) -> pack.close());
	}
}
