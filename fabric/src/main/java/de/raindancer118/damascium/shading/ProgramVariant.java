package de.raindancer118.damascium.shading;

import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.shaders.Program;
import org.lwjgl.opengl.GL13C;

/**
 * A program of a pack made for one kind of vertices, and what it draws into.
 *
 * @param before what it draws into until the deferred programs, and after them. For the shadow both are the same.
 */
record ProgramVariant(Program program, PipelinePrograms.Handle handle, Buffers.Surface before, Buffers.Surface after) {
	/**
	 * Binds everything.
	 * @return whether the blending has to be restored afterwards
	 */
	boolean use(Pipeline pipeline) {
		ScreenQuad.bind(pipeline.translucent ? after : before);
		for (int unit = TextureUnits.LIGHT; unit >= 0; unit--) {
			RenderSystem.activeTexture(GL13C.GL_TEXTURE0 + unit);
			RenderSystem.bindTexture(RenderSystem.getShaderTexture(unit));
		}
		pipeline.bindColors(handle.linked);
		handle.linked.use(pipeline.world.picture);
		return Blending.apply(program);
	}
}
