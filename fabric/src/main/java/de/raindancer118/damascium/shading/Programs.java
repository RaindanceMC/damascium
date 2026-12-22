package de.raindancer118.damascium.shading;

import de.raindancer118.damascium.shaders.PackException;
import de.raindancer118.damascium.shaders.Shader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

/** Collects the programs of a pipeline, so that they can be translated and compiled side by side. */
final class Programs {
	/** A program that is there after {@link #link} */
	static final class Handle {
		private final String name;
		private final Supplier<Shader> translation;
		private final List<String> attributes;
		private final Function<Shader, ToIntFunction<Shader.Uniform>> units;
		Shader shader;
		Linked linked;

		private Handle(String name, Supplier<Shader> translation, List<String> attributes, Function<Shader, ToIntFunction<Shader.Uniform>> units) {
			this.name = name;
			this.translation = translation;
			this.attributes = attributes;
			this.units = units;
		}

		private Linker.Job job() {
			return new Linker.Job(name, shader, attributes);
		}
	}

	private final Linker linker;
	private final Map<String, Value> values;
	private final Map<String, Linked.Picture> images;
	private final List<Handle> waiting = new ArrayList<>();
	private final List<Linked> linked = new ArrayList<>();

	Programs(Linker linker, Map<String, Value> values, Map<String, Linked.Picture> images) {
		this.linker = linker;
		this.values = values;
		this.images = images;
	}

	/** @param units says for a translated shader which texture unit each of its samplers reads */
	Handle add(String name, Supplier<Shader> translation, List<String> attributes, Function<Shader, ToIntFunction<Shader.Uniform>> units) {
		var handle = new Handle(name, translation, attributes, units);
		waiting.add(handle);
		return handle;
	}

	/** @return everything that is waiting, translated */
	List<Handle> translate() {
		try {
			if (linker.collector != null) {
				var translation = CompletableFuture.runAsync(this::translateWaiting);
				linker.collector.await(translation);
				translation.join();
			} else {
				translateWaiting();
			}
		} catch (CompletionException wrapped) {
			throw wrapped.getCause() instanceof PackException broken ? broken : wrapped;
		}
		return waiting;
	}

	private void translateWaiting() {
		waiting.parallelStream().forEach(handle -> handle.shader = handle.shader == null ? handle.translation.get() : handle.shader);
	}

	/** @param all whether this is everything that the pack needs, so that the rest on disk gets old */
	void link(boolean all) {
		translate();
		var jobs = waiting.stream().map(Handle::job).toList();
		if (linker.collector != null) {
			linker.collector.add(jobs);
			waiting.clear();
			return;
		}
		int[] ids = linker.link(jobs);
		for (int i = 0; i < ids.length; i++) {
			var handle = waiting.get(i);
			handle.linked = new Linked(ids[i], handle.name, handle.shader, values, handle.units.apply(handle.shader), images);
			linked.add(handle.linked);
		}
		waiting.clear();
		if (all) {
			linker.tidy(jobs);
		}
	}

	/** @return whether any program reads this texture unit */
	boolean read(int unit) {
		return linked.stream().anyMatch(program -> program.units.get(unit));
	}

	void delete() {
		linked.forEach(Linked::delete);
		linked.clear();
	}
}
