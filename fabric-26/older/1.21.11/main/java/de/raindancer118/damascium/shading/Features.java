package de.raindancer118.damascium.shading;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PerspectiveProjectionMatrixBuffer;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * Draws things on its own in the middle of the picture. Minecraft only notes down what there is to draw, and what it has noted for later
 * must stay where it is.
 */
final class Features {
	/** Where the hand begins to be cut off, in blocks. */
	private static final float NEAR = 0.05F;

	/** Null until something is drawn. */
	private static FeatureRenderDispatcher dispatcher;
	private static PerspectiveProjectionMatrixBuffer projections;

	private Features() {}

	static FeatureRenderDispatcher dispatcher() {
		if (dispatcher == null) {
			var game = Minecraft.getInstance();
			var buffers = game.renderBuffers();
			dispatcher = new FeatureRenderDispatcher(new SubmitNodeStorage(), game.getBlockRenderer(), buffers.bufferSource(),
					game.getAtlasManager(), buffers.outlineBufferSource(), buffers.crumblingBufferSource(), game.font);
		}
		return dispatcher;
	}

	static SubmitNodeStorage storage() {
		return dispatcher().getSubmitNodeStorage();
	}

	/** Draws what was put into {@link #storage}. */
	static void draw() {
		dispatcher().renderAllFeatures();
		Minecraft.getInstance().renderBuffers().bufferSource().endBatch();
	}

	/** Whatever was not drawn is not drawn later either. */
	static void forget() {
		storage().clear();
		storage().endFrame();
	}

	static CameraRenderState camera() {
		return Minecraft.getInstance().gameRenderer.getLevelRenderState().cameraRenderState;
	}

	/** How the hand is seen, without what the setting for the field of view does to the world. */
	static Matrix4f projectionOfHand() {
		var target = Minecraft.getInstance().getMainRenderTarget();
		var renderer = Minecraft.getInstance().gameRenderer;
		float fov = renderer.getFov(renderer.getMainCamera(), renderer.getMainCamera().getPartialTickTime(), false);
		return new Matrix4f().perspective(fov * Mth.DEG_TO_RAD, (float) target.width / target.height, NEAR, renderer.getDepthFar());
	}

	/** Looks at the world in another way for a while. Ends with {@link #restoreView}. */
	static void setView(Matrix4f view, Matrix4f projection, ProjectionType type) {
		if (projections == null) {
			projections = new PerspectiveProjectionMatrixBuffer("Damascium pack");
		}
		RenderSystem.getModelViewStack().pushMatrix().set(view);
		RenderSystem.backupProjectionMatrix();
		RenderSystem.setProjectionMatrix(projections.getBuffer(projection), type);
	}

	static void restoreView() {
		RenderSystem.restoreProjectionMatrix();
		RenderSystem.getModelViewStack().popMatrix();
	}
}
