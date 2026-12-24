package de.raindancer118.damascium.shading;

import de.raindancer118.damascium.shaders.Shader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

/**
 * The programs of a pipeline. First all of them are asked for and translated, which needs no graphics card, later they get what the driver
 * made of them.
 */
final class PipelinePrograms {
	/** Stands for a program from the moment it is asked for, {@link #linked} is there after {@link #take}. */
	static final class Handle {
		private final String name;
		private final Supplier<Shader> translation;
		private final List<String> attributes;
		private final Function<Shader, ToIntFunction<Shader.Uniform>> units;
		Shader shader;
		LinkedProgram linked;
		/** The one to draw with right now, for programs that work on the whole screen: either {@link #linked} or {@link #constant}. */
		LinkedProgram current;
		/** The same with constants, null as long as {@link ConstantUniforms} has none. */
		LinkedProgram constant;

		private Handle(String name, Supplier<Shader> translation, List<String> attributes,
				Function<Shader, ToIntFunction<Shader.Uniform>> units) {
			this.name = name;
			this.translation = translation;
			this.attributes = attributes;
			this.units = units;
		}

		Linker.Job job(Shader shader) {
			return new Linker.Job(name, shader, attributes);
		}
	}

	private final Map<String, UniformValue> values;
	private final Map<String, LinkedProgram.Picture> images;
	/** In the order they were asked for. */
	private final List<Handle> handles = new ArrayList<>();
	/** How many of {@link #handles} are translated. */
	private int translated;
	private final List<LinkedProgram> linked = new ArrayList<>();

	PipelinePrograms(Map<String, UniformValue> values, Map<String, LinkedProgram.Picture> images) {
		this.values = values;
		this.images = images;
	}

	/** @param units says for a translated shader which texture unit each of its samplers reads */
	Handle add(String name, Supplier<Shader> translation, List<String> attributes, Function<Shader, ToIntFunction<Shader.Uniform>> units) {
		var handle = new Handle(name, translation, attributes, units);
		handles.add(handle);
		return handle;
	}

	/**
	 * Works on all cores.
	 * @return what was asked for since the last time, translated
	 */
	List<Handle> translate() {
		var fresh = List.copyOf(handles.subList(translated, handles.size()));
		fresh.parallelStream().forEach(handle -> handle.shader = handle.translation.get());
		translated = handles.size();
		return fresh;
	}

	/** What a {@link Linker} has to make once everything is translated. */
	List<Linker.Job> jobs() {
		return handles.stream().map(handle -> handle.job(handle.shader)).toList();
	}

	/** @param ids the finished programs in the order of {@link #jobs}, from now on they belong to this */
	void take(int[] ids) {
		for (int i = 0; i < ids.length; i++) {
			var handle = handles.get(i);
			handle.current = handle.linked = link(handle, handle.shader, ids[i]);
			linked.add(handle.linked);
		}
	}

	/** @param shader the one of the handle, or another version of it with the same textures */
	LinkedProgram link(Handle handle, Shader shader, int id) {
		return new LinkedProgram(id, handle.name, shader, values, handle.units.apply(shader), images);
	}

	/** @return whether any program reads this texture unit */
	boolean read(int unit) {
		return linked.stream().anyMatch(program -> program.units.get(unit));
	}

	void delete() {
		linked.forEach(LinkedProgram::delete);
		linked.clear();
	}
}
