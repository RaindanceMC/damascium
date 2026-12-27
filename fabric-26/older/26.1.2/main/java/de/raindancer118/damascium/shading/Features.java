package de.raindancer118.damascium.shading;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Projection;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.level.CameraRenderState;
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
	private static ProjectionMatrixBuffer projections;

	private Features() {}

	static FeatureRenderDispatcher dispatcher() {
		if (dispatcher == null) {
			var game = Minecraft.getInstance();
			var buffers = game.renderBuffers();
			dispatcher = new FeatureRenderDispatcher(new SubmitNodeStorage(), game.getModelManager(), buffers.bufferSource(),
					game.getAtlasManager(), buffers.outlineBufferSource(), buffers.crumblingBufferSource(), game.font,
					game.gameRenderer.getGameRenderState());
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
		dispatcher().clearSubmitNodes();
	}

	static CameraRenderState camera() {
		return Minecraft.getInstance().gameRenderer.getGameRenderState().levelRenderState.cameraRenderState;
	}

	/** How the hand is seen, without what the setting for the field of view does to the world. */
	static Matrix4f projectionOfHand() {
		var target = Minecraft.getInstance().getMainRenderTarget();
		var projection = new Projection();
		projection.setupPerspective(NEAR, camera().depthFar, camera().hudFov, target.width, target.height);
		return projection.getMatrix(new Matrix4f());
	}

	/** Looks at the world in another way for a while. Ends with {@link #restoreView}. */
	static void setView(Matrix4f view, Matrix4f projection, ProjectionType type) {
		if (projections == null) {
			projections = new ProjectionMatrixBuffer("Damascium pack");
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
