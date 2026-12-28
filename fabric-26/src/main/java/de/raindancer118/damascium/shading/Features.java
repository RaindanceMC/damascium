package de.raindancer118.damascium.shading;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Projection;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.StagedVertexBuffer;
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

	private static final int FIRST_BYTES = 1 << 20;

	private static final SubmitNodeStorage STORAGE = new SubmitNodeStorage();
	/** Null until something is drawn. */
	private static FeatureRenderDispatcher dispatcher;
	private static ProjectionMatrixBuffer projections;

	private Features() {}

	/** What is put in here comes with the next {@link #draw}. */
	static SubmitNodeStorage storage() {
		return STORAGE;
	}

	/** Draws what was put into {@link #storage}. No render pass may be open. */
	static void draw() {
		if (dispatcher == null) {
			var game = Minecraft.getInstance();
			dispatcher = new FeatureRenderDispatcher(game.gameRenderer.renderBuffers(), game.getModelManager(), game.getAtlasManager(),
					game.font,
					game.gameRenderer.gameRenderState());
			// Minecraft's own vertices for this picture are waiting in the other one
			dispatcher.stagedVertexBuffer = new StagedVertexBuffer(() -> "Damascium pack", FIRST_BYTES);
		}
		var target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
		try (var frame = dispatcher.prepareFrame(STORAGE);
				var pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Damascium pack",
						RenderPassLayouts.COLOR_DEPTH, target.getColorTextureView(), Optional.empty(), target.getDepthTextureView(),
						OptionalDouble.empty())) {
			RenderSystem.bindDefaultUniforms(pass);
			FeatureRenderDispatcher.renderAllFeatures(pass, frame);
		} catch (RuntimeException broken) {
			giveUp();
			throw broken;
		}
		VertexMarks.forget();
	}

	/** One that breaks off in the middle counts as in use forever, so the next picture needs another one. */
	private static void giveUp() {
		var broken = dispatcher;
		dispatcher = null;
		broken.stagedVertexBuffer.close();
		broken.close();
	}

	/** Whatever was not drawn is not drawn later either. */
	static void forget() {
		STORAGE.getSubmitsPerOrder().clear();
	}

	/** The graphics card may use the vertices of this picture again once it is done with them. */
	static void endFrame() {
		if (dispatcher != null) {
			dispatcher.stagedVertexBuffer.endFrame();
		}
	}

	static CameraRenderState camera() {
		return Minecraft.getInstance().gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
	}

	/** How packs see the hand, without what the setting for the field of view does to the world. */
	static Matrix4f projectionOfHand() {
		var target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
		var projection = new Projection();
		projection.setupPerspective(NEAR, camera().depthFar, camera().hudFov, target.width, target.height);
		return ClassicDepth.classic(projection.getMatrix(new Matrix4f()));
	}

	/**
	 * Looks at the world in another way for a while. Ends with {@link #restoreView}.
	 * @param projection the way packs count
	 */
	static void setView(Matrix4f view, Matrix4f projection, ProjectionType type) {
		if (projections == null) {
			projections = new ProjectionMatrixBuffer("Damascium pack");
		}
		RenderSystem.getModelViewStack().pushMatrix().set(view);
		RenderSystem.backupProjectionMatrix();
		RenderSystem.setProjectionMatrix(projections.getBuffer(ClassicDepth.minecrafts(projection)), type);
	}

	static void restoreView() {
		RenderSystem.restoreProjectionMatrix();
		RenderSystem.getModelViewStack().popMatrix();
	}
}
