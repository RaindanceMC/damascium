package de.raindancer118.damascium.shading;

import de.raindancer118.damascium.shaders.PackException;
import de.raindancer118.damascium.shaders.Shader;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * No rain, no water in front of the eyes, the size of the window: some numbers stay the same for minutes. Programs for the whole screen are
 * made once more with these written down, so that the driver leaves out everything they switch off. See docs/proof/shading.md.
 */
public final class ConstantUniforms {
	/** What changes because of the weather, a potion or a setting, and never all the time */
	static final List<String> NAMES = List.of("isEyeInWater", "rainStrength", "wetness", "thunderStrength", "blindness", "blindFactor",
			"darknessFactor", "darknessLightFactor", "nightVision", "screenBrightness", "viewWidth", "viewHeight", "aspectRatio", "near",
			"far", "dhNearPlane", "dhFarPlane", "dhRenderDistance", "hasSkylight", "hasCeiling", "ambientLight", "bedrockLevel",
			"heightLimit", "logicalHeightLimit", "cloudHeight", "currentColorSpace", "hideGUI", "isSpectator");

	/** Only the benchmark turns it off. */
	public static boolean on = true;

	private static final Logger LOG = LoggerFactory.getLogger("Damascium");

	/** One program that the driver is busy with */
	private record Work(PipelinePrograms.Handle handle, Shader shader, Linker.Begun program) {}

	private final Linker linker;
	private final PipelinePrograms programs;
	private final List<PipelinePrograms.Handle> handles;
	private final List<String> names;
	private final List<UniformValue> values;
	private final float[] numbers;
	private final StableValues calm;
	private final Queue<PipelinePrograms.Handle> left = new ArrayDeque<>();
	private Work work;

	/** @param handles the programs that it may replace, all of them linked */
	ConstantUniforms(Linker linker, PipelinePrograms programs, List<PipelinePrograms.Handle> handles, Map<String, UniformValue> values) {
		this.linker = linker;
		this.programs = programs;
		// Without the answer whether a program is ready, waiting for one would be seen
		this.handles = linker.tellsProgress() ? handles.stream().filter(handle -> asks(handle.shader, NAMES)).toList() : List.of();
		names = NAMES.stream()
				.filter(name -> values.containsKey(name) && this.handles.stream().anyMatch(handle -> asks(handle.shader, List.of(name))))
				.toList();
		this.values = names.stream().map(values::get).toList();
		numbers = new float[names.size()];
		calm = new StableValues(numbers.length);
	}

	private static boolean asks(Shader shader, List<String> names) {
		return shader.uniforms.stream().anyMatch(uniform -> names.contains(uniform.name()));
	}

	/** Once per picture, before the first program runs. Never takes long. */
	void next(int picture, long time) {
		if (names.isEmpty()) {
			return;
		}
		for (int i = 0; i < numbers.length; i++) {
			var value = values.get(i);
			value.refresh(picture);
			numbers[i] = value.number(0);
		}
		calm.next(numbers, time);
		boolean fits = on && calm.fits();
		for (var handle : handles) {
			handle.current = fits && handle.steady != null ? handle.steady : handle.linked;
		}
		if (calm.wantsOthers(time)) {
			forget();
			calm.write();
			left.addAll(handles);
		} else if (work != null) {
			finish();
		} else if (!left.isEmpty() && calm.fits()) {
			begin(left.remove());
		}
	}

	private void begin(PipelinePrograms.Handle handle) {
		var constants = new HashMap<String, Float>();
		for (int i = 0; i < numbers.length; i++) {
			constants.put(names.get(i), numbers[i]);
		}
		var shader = handle.shader.withConstants(constants);
		if (shader != null) {
			work = new Work(handle, shader, linker.begin(handle.job(shader)));
		}
	}

	private void finish() {
		if (!work.program.isReady()) {
			return;
		}
		var handle = work.handle;
		try {
			if (!work.program.finish()) {
				return;
			}
			handle.steady = programs.link(handle, work.shader, work.program.program);
		} catch (PackException refused) {
			// The one with the uniforms goes on
			LOG.debug("No constants for this one", refused);
		}
		work = null;
	}

	private void forget() {
		left.clear();
		if (work != null) {
			work.program.delete();
			work = null;
		}
		for (var handle : handles) {
			handle.current = handle.linked;
			if (handle.steady != null) {
				handle.steady.delete();
				handle.steady = null;
			}
		}
	}

	void delete() {
		forget();
	}
}
