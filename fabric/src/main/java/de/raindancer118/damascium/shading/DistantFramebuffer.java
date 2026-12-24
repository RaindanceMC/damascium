package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.*;

import com.seibel.distanthorizons.api.interfaces.override.rendering.IDhApiFramebuffer;

/** Lets Distant Horizons draw into the buffers that the pack has for the program at hand. */
final class DistantFramebuffer implements IDhApiFramebuffer {
	@Override
	public boolean overrideThisFrame() {
		return DistantHorizons.part() != null;
	}

	@Override
	public void bind() {
		glBindFramebuffer(GL_FRAMEBUFFER, getId());
	}

	@Override
	public int getId() {
		var variant = DistantHorizons.part().variant;
		return (DistantHorizons.current().pipeline.translucent ? variant.after() : variant.before()).id();
	}

	@Override
	public int getStatus() {
		return GL_FRAMEBUFFER_COMPLETE;
	}

	@Override
	public void addDepthAttachment(int texture, boolean stencil) {
		// The pack has its own
	}

	@Override
	public void addColorAttachment(int index, int texture) {
		// The pack has its own
	}

	@Override
	public void destroy() {
		// Belongs to the pipeline
	}
}
