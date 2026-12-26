package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.glDeleteFramebuffers;

import com.mojang.blaze3d.platform.GlStateManager;
import de.raindancer118.damascium.engine.DepthSeam;
import de.raindancer118.damascium.shaders.DistantInputs;
import net.minecraft.client.Minecraft;

/**
 * Tells a pack how far away far terrain is if it takes that for terrain nearby. Far water is drawn into a depth of its own, which has 0
 * where anything nearby is and otherwise the depth of the game. See docs/proof/horizon.md, 10.
 */
final class JoinedDepth {
	private final Pipeline pipeline;
	private int texture;
	/** For nothing but this depth, and for nothing but that of the pack. */
	private final int[] framebuffers = new int[2];
	/** Whether it is there for this picture. */
	private boolean isThere;
	private boolean hasWater;

	JoinedDepth(Pipeline pipeline) {
		this.pipeline = pipeline;
	}

	/** @param texture has the size of the picture and belongs to the caller */
	void resize(int texture) {
		delete();
		this.texture = texture;
		framebuffers[0] = DepthSeam.framebuffer(texture);
		framebuffers[1] = DepthSeam.framebuffer(pipeline.depth());
	}

	/** At the start of each picture. */
	void begin() {
		isThere = false;
		hasWater = false;
	}

	/**
	 * Once everything solid is there but the hand.
	 * @param solid the depth of solid far terrain
	 */
	void join(int solid) {
		var distance = pipeline.world.distance;
		if (!distance.takesHorizonForNear()) {
			return;
		}
		GlStateManager._viewport(0, 0, pipeline.width(), pipeline.height());
		DepthSeam.get().join(framebuffers[0], pipeline.depth(), solid,
				DepthSeam.Change.between(DistantInputs.NEAR, distance.far, DepthSeam.NEAR_OF_MINECRAFT, distance.endOfDepth()));
		isThere = true;
		tell();
	}

	void waterFollows() {
		hasWater = true;
	}

	/** Once far water is there. */
	void joinWater() {
		if (isThere && hasWater) {
			GlStateManager._viewport(0, 0, pipeline.width(), pipeline.height());
			tell();
		}
	}

	private void tell() {
		DepthSeam.get().tell(framebuffers[1], texture, DepthSeam.Change.NONE);
		Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
		ScreenQuad.forgetBinding();
	}

	/** @return the texture, or 0 as long as it is not there in this picture */
	int texture() {
		return isThere ? texture : 0;
	}

	void delete() {
		glDeleteFramebuffers(framebuffers);
	}
}
