package de.raindancer118.damascium.shading;

import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import de.raindancer118.damascium.shaders.RenderStage;

/**
 * Follows Minecraft through the parts of a picture.
 *
 * @param own what Minecraft does itself between them
 * @param begin once the old picture is wiped away
 */
public record Passes(FrameGraphBuilder.Inspector own, Runnable begin) implements FrameGraphBuilder.Inspector {
	@Override
	public void acquireResource(String name) {
		own.acquireResource(name);
	}

	@Override
	public void releaseResource(String name) {
		own.releaseResource(name);
	}

	/** What is on top of everything wipes the depth away, so the pack has to be done before. */
	@Override
	public void beforeExecutePass(String name) {
		if (name.equals("always_on_top")) {
			Frame.end();
		}
		own.beforeExecutePass(name);
	}

	@Override
	public void afterExecutePass(String name) {
		own.afterExecutePass(name);
		if (name.equals("clear")) {
			begin.run();
			Frame.stage(RenderStage.CUSTOM_SKY);
		} else {
			Frame.noEntity();
			Frame.stage(RenderStage.NONE);
		}
	}
}
