package de.raindancer118.damascium.shading;

import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.shaders.Program;
import org.lwjgl.opengl.GL13C;

/**
 * A program of a pack made for one kind of vertices, and what it draws into.
 *
 * @param after the deferred programs, the same as before for the shadow
 */
record Variant(Program program, Programs.Handle handle, Buffers.Surface before, Buffers.Surface after) {
	/** Binds everything. @return whether the blending has to be restored afterwards */
	boolean use(Pipeline pipeline) {
		Screen.bind(pipeline.translucent ? after : before);
		for (int unit = Units.LIGHT; unit >= 0; unit--) {
			RenderSystem.activeTexture(GL13C.GL_TEXTURE0 + unit);
			RenderSystem.bindTexture(RenderSystem.getShaderTexture(unit));
		}
		pipeline.bindColors(handle.linked);
		handle.linked.use(pipeline.world.picture);
		return Blending.apply(program);
	}
}
