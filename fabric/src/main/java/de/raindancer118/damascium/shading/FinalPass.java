package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.*;

import com.mojang.blaze3d.pipeline.RenderTarget;
import de.raindancer118.damascium.shaders.Program;
import de.raindancer118.damascium.shaders.ProgramId;
import de.raindancer118.damascium.shaders.TextureStage;
import java.util.stream.Stream;

/** The last step of a picture: brings the color buffers of a pack onto the screen, with its program "final" or as they are. */
final class FinalPass {
	private final Pipeline pipeline;
	private final ScreenPasses computes;
	/** Which textures of the color buffers hold what the pass before has drawn. */
	private final boolean[] sides;
	/** Both are null if the pack has no such program, {@link #copied} is the picture then. */
	private final Program program;
	private final PipelinePrograms.Handle handle;
	private final Buffers.Surface copied;

	FinalPass(Pipeline pipeline, boolean[] sides) {
		this.pipeline = pipeline;
		this.sides = sides;
		var colors = pipeline.colors;
		var written = new boolean[colors.count()];
		computes = new ScreenPasses(pipeline, colors);
		if (!pipeline.dimension.finalComputes.isEmpty()) {
			for (var compute : pipeline.dimension.finalComputes) {
				computes.add(compute, pipeline.add(compute, TextureStage.COMPOSITE, written));
			}
			computes.endStep(sides);
		}
		program = pipeline.dimension.own(ProgramId.FINAL);
		if (program == null) {
			handle = null;
			copied = colors.surface(new int[] {0}, sides, null);
			return;
		}
		copied = null;
		handle = pipeline.add(program, TextureStage.COMPOSITE, written);
		for (int buffer : program.mipmaps) {
			colors.needMipmaps(buffer);
		}
	}

	Stream<PipelinePrograms.Handle> handles() {
		return Stream.concat(computes.handles(), Stream.ofNullable(handle));
	}

	void reportTo(BufferLeftovers leftovers) {
		computes.reportTo(leftovers, true, sides);
		if (program == null) {
			leftovers.read(0, sides[0]);
		} else {
			leftovers.read(handle, sides);
		}
	}

	void run(RenderTarget screen, int width, int height) {
		computes.run(width, height);
		if (program == null) {
			glBlitNamedFramebuffer(copied.id(), screen.frameBufferId, 0, 0, copied.width, copied.height, 0, 0, width, height,
					GL_COLOR_BUFFER_BIT, GL_NEAREST);
			return;
		}
		screen.bindWrite(true);
		ScreenQuad.start();
		pipeline.textures.bindStorages();
		pipeline.read(pipeline.colors, sides);
		for (int buffer : program.mipmaps) {
			pipeline.colors.makeMipmaps(buffer, sides[buffer]);
		}
		pipeline.bindColors(handle.current);
		Blending.replace(program);
		handle.current.use(pipeline.world.picture);
		ScreenQuad.draw();
		ScreenQuad.stop();
	}
}
