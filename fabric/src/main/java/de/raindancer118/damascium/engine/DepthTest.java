package de.raindancer118.damascium.engine;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11C;

/** What the shaders have to know to test something against the depth that a picture has so far. See depth.glsl. */
final class DepthTest {
	/** Beyond the texture units Minecraft keeps track of, and those in {@link TerrainRenderer}. */
	private static final int PYRAMID_UNIT = 14;
	private static final int DEPTH_UNIT = 15;

	/** What the card rounds corners to, in pixels. */
	static final float SNAP = 1F / (1 << GL11C.glGetInteger(GL11C.GL_SUBPIXEL_BITS));

	private final DepthPyramid pyramid = new DepthPyramid(DEPTH_UNIT, PYRAMID_UNIT);
	/** Null without a shader pack, which may move the corners. */
	private final CornerFeedback feedback;
	private final boolean isWindy;
	private final Matrix4f viewProjection = new Matrix4f();
	private CameraPrecision precision;
	private Vector3f eye;
	private int width;
	private int height;

	/** @param feedback null if nothing moves */
	DepthTest(CornerFeedback feedback) {
		this(feedback, false);
	}

	private DepthTest(CornerFeedback feedback, boolean isWindy) {
		this.feedback = feedback;
		this.isWindy = isWindy;
	}

	/** For terrain nearby without a shader pack. */
	static DepthTest ofWind() {
		return new DepthTest(null, true);
	}

	/** Takes the depth as it is now. */
	void look(int depthTexture, int width, int height, Viewpoint viewpoint) {
		this.width = width;
		this.height = height;
		pyramid.build(depthTexture, width, height);
		precision = new CameraPrecision(viewpoint.view(), viewpoint.projection());
		eye = CameraPrecision.eye(viewpoint.viewProjection(viewProjection));
	}

	/** Tells a compute shader how to find a place on the screen, and how far off its answer may be. */
	void describe(Program program, Viewpoint viewpoint) {
		viewpoint.setCamera(program, "CameraBlock", "CameraOffset");
		if (feedback != null) {
			feedback.allowMovement(program, viewpoint.projection(), width, height);
		} else {
			Mood.now().allowMovement(program, isWindy);
		}
		program.set("Eye", eye.x, eye.y, eye.z);
		program.set("ViewProjection", viewProjection);
		program.set("Magnitude", precision.magnitude);
		program.set("DepthOf", precision.depthOf[0], precision.depthOf[1]);
		program.set("Snap", SNAP);
		program.set("ScreenSize", (float) width, height);
		program.set("Pyramid", PYRAMID_UNIT);
		program.set("Levels", DepthPyramid.LEVELS);
	}

	void delete() {
		pyramid.delete();
	}
}
