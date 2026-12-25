package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.*;

import de.raindancer118.damascium.engine.FramePacing;
import de.raindancer118.damascium.shaders.Compute;
import de.raindancer118.damascium.shaders.Program;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Programs and compute shaders that work on the whole screen, one after another.
 *
 * <p>Which texture of a buffer each of them reads and writes only depends on the order, so it is known once the chain is built.
 */
final class ScreenPasses {
	private record ComputeStep(Compute compute, PipelinePrograms.Handle handle) {}

	/**
	 * Some compute shaders and the program behind them.
	 *
	 * @param program null if there are only compute shaders
	 * @param sides which textures of the buffers all of them read
	 * @param mipmaps for each of the buffers that the program wants smaller sizes of, null as long as nobody knows who looks at them
	 */
	private record Step(List<ComputeStep> computes, Program program, PipelinePrograms.Handle handle, Buffers.Surface surface,
			boolean[] sides,
			UnusedMipmaps.Made[] mipmaps) {
		Stream<PipelinePrograms.Handle> handles() {
			return Stream.concat(computes.stream().map(ComputeStep::handle), Stream.ofNullable(handle));
		}
	}

	/** What a program has written into images and buffers, the next one sees it only behind a barrier. */
	private static final int WRITES = GL_SHADER_IMAGE_ACCESS_BARRIER_BIT | GL_TEXTURE_FETCH_BARRIER_BIT | GL_SHADER_STORAGE_BARRIER_BIT
			| GL_TEXTURE_UPDATE_BARRIER_BIT | GL_COMMAND_BARRIER_BIT;

	private final Pipeline pipeline;
	private final Buffers target;
	private final List<Step> steps = new ArrayList<>();
	/** Those that wait for the end of their step. */
	private List<ComputeStep> computes = new ArrayList<>();

	ScreenPasses(Pipeline pipeline, Buffers target) {
		this.pipeline = pipeline;
		this.target = target;
	}

	boolean isEmpty() {
		return steps.isEmpty();
	}

	/** Everything that runs in here. */
	Stream<PipelinePrograms.Handle> handles() {
		return steps.stream().flatMap(Step::handles);
	}

	Stream<LinkedProgram> linked() {
		return handles().map(handle -> handle.linked);
	}

	/** Compute shaders run before the program that ends their step. */
	void add(Compute compute, PipelinePrograms.Handle handle) {
		computes.add(new ComputeStep(compute, handle));
	}

	/**
	 * Ends a step that has only compute shaders.
	 * @param sides which textures it reads
	 */
	void endStep(boolean[] sides) {
		endStep(null, null, null, sides);
	}

	void endStep(Program program, PipelinePrograms.Handle handle, Buffers.Surface surface, boolean[] sides) {
		int mipmaps = program == null ? 0 : program.mipmaps.length;
		steps.add(new Step(computes, program, handle, surface, sides.clone(), new UnusedMipmaps.Made[mipmaps]));
		computes = new ArrayList<>();
	}

	/** @param reading which textures of the color buffers the programs read if the chain works on others */
	void reportTo(BufferLeftovers leftovers, boolean ownsColors, boolean[] reading) {
		for (var step : steps) {
			var sides = ownsColors ? step.sides : reading;
			for (var compute : step.computes) {
				leftovers.read(compute.handle, sides);
			}
			if (step.program == null) {
				continue;
			}
			for (int i = 0; i < step.mipmaps.length && ownsColors; i++) {
				int buffer = step.program.mipmaps[i];
				step.mipmaps[i] = leftovers.mipmaps.make(buffer, sides[buffer]);
			}
			leftovers.read(step.handle, sides);
			if (ownsColors) {
				leftovers.draw(step.program.drawBuffers, step.surface.second,
						step.surface.isWhole() && BufferLeftovers.covers(step.program, step.handle.shader));
			}
		}
	}

	/** @param width and height of what compute shaders see as their screen */
	void run(int width, int height) {
		if (steps.isEmpty()) {
			return;
		}
		ScreenQuad.start();
		pipeline.textures.bindStorages();
		for (var step : steps) {
			FramePacing.mark();
			pipeline.read(target, step.sides);
			for (var compute : step.computes) {
				dispatch(compute, width, height);
			}
			if (!step.computes.isEmpty()) {
				glMemoryBarrier(WRITES);
			}
			if (step.program != null) {
				makeMipmaps(step);
				draw(step);
			}
		}
		ScreenQuad.stop();
	}

	private void dispatch(ComputeStep step, int width, int height) {
		var linked = step.handle.current;
		pipeline.bindColors(linked);
		linked.use(pipeline.world.picture);
		var compute = step.compute;
		if (compute.indirect != null) {
			glBindBuffer(GL_DISPATCH_INDIRECT_BUFFER, pipeline.textures.storage(compute.indirect.buffer()));
			glDispatchComputeIndirect(compute.indirect.offset());
			glBindBuffer(GL_DISPATCH_INDIRECT_BUFFER, 0);
		} else if (compute.groups != null) {
			glDispatchCompute(compute.groups[0], compute.groups[1], compute.groups[2]);
		} else {
			glDispatchCompute(groups(width * compute.screen[0], linked.groupSize[0]),
					groups(height * compute.screen[1], linked.groupSize[1]), 1);
		}
		glMemoryBarrier(WRITES);
	}

	/** @return how many groups of a size cover so many pixels */
	private static int groups(float pixels, int size) {
		return ((int) Math.ceil(pixels) + size - 1) / size;
	}

	private void makeMipmaps(Step step) {
		for (int i = 0; i < step.mipmaps.length; i++) {
			if (step.mipmaps[i] == null || step.mipmaps[i].isNeeded()) {
				int buffer = step.program.mipmaps[i];
				target.makeMipmaps(buffer, step.sides[buffer]);
			}
		}
	}

	private void draw(Step step) {
		var linked = step.handle.current;
		pipeline.bindColors(linked);
		var surface = step.surface;
		var view = step.program.viewport;
		glBindFramebuffer(GL_FRAMEBUFFER, surface.id());
		glViewport((int) (surface.width * view.x()), (int) (surface.height * view.y()), (int) (surface.width * view.scale()),
				(int) (surface.height * view.scale()));
		Blending.replace(step.program);
		linked.use(pipeline.world.picture);
		ScreenQuad.draw();
		if (linked.writesImages() || pipeline.textures.hasStorages()) {
			glMemoryBarrier(WRITES);
		}
	}
}
