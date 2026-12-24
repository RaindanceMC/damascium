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
	private record Work(Compute compute, PipelinePrograms.Handle handle) {}

	/** @param smaller for each of the buffers that the program wants smaller sizes of, null as long as nobody knows who looks at them */
	private record Step(List<Work> works, Program program, PipelinePrograms.Handle handle, Buffers.Surface surface, boolean[] sides,
			UnusedMipmaps.Made[] smaller) {}

	private final Pipeline pipeline;
	private final Buffers target;
	private final List<Step> steps = new ArrayList<>();
	private List<Work> works = new ArrayList<>();

	ScreenPasses(Pipeline pipeline, Buffers target) {
		this.pipeline = pipeline;
		this.target = target;
	}

	boolean isEmpty() {
		return steps.isEmpty();
	}

	/** Everything that runs in here */
	Stream<LinkedProgram> linked() {
		return steps.stream().flatMap(step -> Stream.concat(step.works.stream().map(Work::handle), Stream.ofNullable(step.handle)))
				.map(handle -> handle.linked);
	}

	/** Compute shaders run before the next {@link #then}. */
	void add(Compute compute, PipelinePrograms.Handle handle) {
		works.add(new Work(compute, handle));
	}

	/**
	 * @param program null if there were only compute shaders
	 * @param sides which textures it reads
	 */
	void then(Program program, PipelinePrograms.Handle handle, Buffers.Surface surface, boolean[] sides) {
		steps.add(new Step(works, program, handle, surface, sides.clone(),
				new UnusedMipmaps.Made[program == null ? 0 : program.mipmaps.length]));
		works = new ArrayList<>();
	}

	Stream<PipelinePrograms.Handle> handles() {
		return steps.stream().flatMap(step -> Stream.concat(step.works.stream().map(Work::handle), Stream.ofNullable(step.handle)));
	}

	/** @param reading which textures of the color buffers the programs read if the chain works on others */
	void tell(BufferLeftovers leftovers, boolean ownsColors, boolean[] reading) {
		for (var step : steps) {
			var sides = ownsColors ? step.sides : reading;
			for (var work : step.works) {
				leftovers.read(work.handle, sides);
			}
			if (step.program != null) {
				for (int i = 0; i < step.smaller.length && ownsColors; i++) {
					int buffer = step.program.mipmaps[i];
					step.smaller[i] = leftovers.smaller.make(buffer, sides[buffer]);
				}
				leftovers.read(step.handle, sides);
				if (ownsColors) {
					leftovers.draw(step.program.drawBuffers, step.surface.second,
							step.surface.isWhole() && BufferLeftovers.covers(step.program, step.handle.shader));
				}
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
			for (var work : step.works) {
				run(work, width, height);
			}
			if (!step.works.isEmpty()) {
				glMemoryBarrier(GL_SHADER_IMAGE_ACCESS_BARRIER_BIT | GL_TEXTURE_FETCH_BARRIER_BIT | GL_SHADER_STORAGE_BARRIER_BIT
						| GL_COMMAND_BARRIER_BIT);
			}
			if (step.program == null) {
				continue;
			}
			for (int i = 0; i < step.smaller.length; i++) {
				if (step.smaller[i] == null || step.smaller[i].isNeeded()) {
					int buffer = step.program.mipmaps[i];
					target.smooth(buffer, step.sides[buffer]);
				}
			}
			var linked = step.handle.current;
			pipeline.bindColors(linked);
			var view = step.program.viewport;
			var surface = step.surface;
			glBindFramebuffer(GL_FRAMEBUFFER, surface.id());
			glViewport((int) (surface.width * view.x()), (int) (surface.height * view.y()), (int) (surface.width * view.scale()),
					(int) (surface.height * view.scale()));
			Blending.replace(step.program);
			linked.use(pipeline.world.picture);
			ScreenQuad.draw();
			if (linked.writesImages() || pipeline.textures.hasStorages()) {
				glMemoryBarrier(GL_SHADER_IMAGE_ACCESS_BARRIER_BIT | GL_TEXTURE_FETCH_BARRIER_BIT | GL_SHADER_STORAGE_BARRIER_BIT);
			}
		}
		ScreenQuad.stop();
	}

	private void run(Work work, int width, int height) {
		var linked = work.handle.current;
		pipeline.bindColors(linked);
		linked.use(pipeline.world.picture);
		var compute = work.compute;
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
		glMemoryBarrier(GL_SHADER_IMAGE_ACCESS_BARRIER_BIT | GL_TEXTURE_FETCH_BARRIER_BIT | GL_SHADER_STORAGE_BARRIER_BIT);
	}

	private static int groups(float pixels, int size) {
		return ((int) Math.ceil(pixels) + size - 1) / size;
	}
}
