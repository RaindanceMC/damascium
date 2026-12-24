package de.raindancer118.damascium.shading;

import de.raindancer118.damascium.shaders.ShaderPack;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A pack on its way to the screen, for one dimension. It is read and translated beside the game and gets its programs bit by bit, only
 * {@link #create} holds up a frame. See docs/proof/shading.md, 14.
 */
final class PendingPack {
	private record Translated(ShaderPack pack, Pipeline pipeline, long nanos) {}

	private static final Logger LOG = LoggerFactory.getLogger("Damascium");
	/** The files of all programs that a pack used in a dimension, by both names. */
	private static final Map<String, List<String>> USED = new HashMap<>();

	private final long start = System.nanoTime();
	private final String name;
	private final String dimension;
	private final boolean isDistant = Distance.isDrawn();
	private final Linker linker = new Linker(PackConfig.cache());
	private final CompletableFuture<Translated> translation;
	/** Null until the translation is done, and after {@link #create}. */
	private Linking linking;
	/** When the last program was there, 0 before. */
	private long linkedAt;

	PendingPack(String name, String dimension) {
		this.name = name;
		this.dimension = dimension;
		var opening = Shading.opening(name);
		var used = USED.get(name + "/" + dimension);
		linker.guess(used == null ? Prepared.guess(PackConfig.cache(), name, dimension) : used);
		translation = CompletableFuture.supplyAsync(() -> translate(opening, dimension));
	}

	/** On another thread. */
	private Translated translate(Shading.Opening opening, String dimension) {
		ShaderPack pack = null;
		try {
			pack = opening.open();
			return new Translated(pack, Pipeline.translate(pack, pack.dimension(dimension)), System.nanoTime() - start);
		} catch (IOException | RuntimeException broken) {
			if (pack != null) {
				pack.close();
			}
			throw new CompletionException(broken);
		}
	}

	boolean isFor(String name, String dimension) {
		return this.name.equals(name) && this.dimension.equals(dimension) && isDistant == Distance.isDrawn();
	}

	/** @return how many programs there are, 0 while that is not known yet */
	int total() {
		return linking == null ? 0 : linking.total();
	}

	int done() {
		return linking == null ? 0 : linking.done();
	}

	/**
	 * Does a part of the work.
	 * @param until when to stop, some of {@link System#nanoTime}.
	 * @return whether {@link #create} may be called
	 */
	boolean advance(long until) throws IOException {
		if (linking == null) {
			if (!translation.isDone()) {
				linker.loadGuesses(until);
				return false;
			}
			linking = new Linking(linker, translated().pipeline.programs.jobs());
		}
		if (!linking.advance(until, Integer.MAX_VALUE)) {
			return false;
		}
		for (var refused : linking.refused) {
			if (refused != null) {
				throw refused;
			}
		}
		linker.endGuesses();
		linkedAt = linkedAt == 0 ? System.nanoTime() : linkedAt;
		return true;
	}

	/** Waits for the translation and tells what was wrong with it. */
	private Translated translated() throws IOException {
		try {
			return translation.join();
		} catch (CompletionException wrapped) {
			if (wrapped.getCause() instanceof IOException broken) {
				throw broken;
			}
			throw wrapped.getCause() instanceof RuntimeException broken ? broken : wrapped;
		}
	}

	/** The last step. From here on the pipeline and the pack belong to the caller. */
	Pipeline create() throws IOException {
		var translated = translated();
		long before = System.nanoTime();
		int[] programs = linking.programs;
		linking = null;
		translated.pipeline.create(linker, programs);
		var files = translated.pipeline.programs.jobs().stream().map(linker::file).toList();
		USED.put(name + "/" + dimension, files);
		linker.keep(files);
		LOG.info(
				"Shader pack {} is ready after {} ms: translated in {} ms, {} programs compiled and {} from the disk in {} ms, set up in {} ms",
				name, millis(System.nanoTime() - start), millis(translated.nanos), linker.compiled, linker.kept,
				millis(linkedAt - start - translated.nanos), millis(System.nanoTime() - before));
		return translated.pipeline;
	}

	private static long millis(long nanos) {
		return nanos / 1_000_000;
	}

	ShaderPack pack() throws IOException {
		return translated().pack;
	}

	/** Instead of {@link #create}. */
	void cancel() {
		linker.endGuesses();
		if (linking != null) {
			linking.delete();
		}
		translation.thenAccept(translated -> {
			translated.pipeline.delete();
			translated.pack.close();
		});
	}
}
