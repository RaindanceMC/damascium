package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.shading.TerrainPasses;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** Prepares the programs of a shader pack to draw terrain with, and finds out which order of the draws is faster with them. */
final class PackPainter {
	/** Depth and color in one go, or first all depth and then the colors of what is in front. */
	enum Step {
		BOTH, DEPTH, COLOR
	}

	/** Where the corners report, after the five storage buffers that pack.glsl reads. */
	private static final int FEEDBACK_BINDING = TerrainPasses.FIRST_STORAGE + 5;
	/** Packs smooth edges by moving the picture by up to half a pixel per frame. */
	private static final float MOVED_PIXELS = 2;
	/** Known before other threads ask for the texts, because only the render thread can find out. */
	private static final String TEXELS = CornerViews.isTexture() ? "#define DAMASCIUM_TEXELS\n" : "";

	static {
		TerrainPasses.provide(PackPainter::inputs);
	}

	final TerrainPasses passes;
	final CornerFeedback feedback = new CornerFeedback();
	private final Map<Integer, Program> programs = new HashMap<>();
	private final Trial trial = new Trial();
	private final GpuStopwatch stopwatch = new GpuStopwatch(trial::took);

	PackPainter(TerrainPasses passes) {
		this.passes = passes;
	}

	/** Loads the class. From then on packs know what their programs get from Damascium. */
	static void introduce() {}

	/** @return what goes in front of the vertex shader of a pack for a layer */
	static String inputs(int layer, boolean isShadow) {
		var text = new StringBuilder(TEXELS);
		if (isShadow) {
			text.append("#define DAMASCIUM_SHADOW\n");
		} else if (layer < Layer.OPAQUE) {
			text.append("#define DAMASCIUM_LISTED\n");
		}
		return text.append(ShaderTexts.read("pack.glsl")).toString();
	}

	/**
	 * Binds everything but the buffers that belong to the draws.
	 * @return null if the pack leaves this layer out
	 */
	Program begin(int layer, Step step, Viewpoint viewpoint) {
		var view = viewpoint.view();
		var projection = viewpoint.projection();
		Layer.type(layer).setupRenderState();
		int id = step == Step.DEPTH ? passes.beginDepth(layer, view, projection) : passes.begin(layer, view, projection);
		if (step == Step.DEPTH) {
			RenderSystem.colorMask(false, false, false, false);
		} else if (step == Step.COLOR) {
			RenderSystem.depthMask(false);
		}
		if (id == 0) {
			return null;
		}
		var program = programs.computeIfAbsent(id, Program::of);
		viewpoint.setCamera(program, "damascium_CameraBlock", "damascium_CameraOffset");
		if (!passes.isShadow()) {
			program.set("damascium_Back", viewpoint.viewProjection(new Matrix4f()).invert());
			program.set("damascium_Loose", feedback.movement, movementPerDistance(projection));
			if (layer < Layer.OPAQUE) {
				program.set("damascium_Straight", withoutDepth(viewpoint.viewProjection(new Matrix4f())).invert());
				program.set("damascium_Turn", feedback.turn());
				program.set("damascium_Layer", layer);
			}
		}
		feedback.bind(FEEDBACK_BINDING);
		return program;
	}

	/** @return the matrix from a place to x, y and w of what it is multiplied to, and 1 */
	private static Matrix4f withoutDepth(Matrix4f viewProjection) {
		return viewProjection.setRow(2, viewProjection.getRow(3, new Vector4f())).setRow(3, new Vector4f(0, 0, 0, 1));
	}

	void end(int layer) {
		RenderSystem.colorMask(true, true, true, true);
		RenderSystem.depthMask(true);
		passes.end();
		Layer.type(layer).clearRenderState();
	}

	/** @return whether this frame draws the depth of the terrain before its colors. See docs/PROOF.md, lemma 10 */
	boolean startOpaque(Matrix4f view) {
		trial.look(view);
		boolean depthFirst = passes.hasDepth() && trial.second();
		if (trial.wantsTime()) {
			stopwatch.start(depthFirst);
		}
		return depthFirst;
	}

	void stopOpaque() {
		stopwatch.stop();
		feedback.update();
	}

	/** Tells the culling how far the pack may move and turn what it tests. */
	void allowMovement(Program culling, Matrix4f projection) {
		culling.set("Loose", feedback.movement, movementPerDistance(projection));
		culling.set("Tilt", feedback.tilt.of(Layer.SOLID), feedback.tilt.of(Layer.MIPPED), feedback.tilt.of(Layer.CUTOUT));
	}

	/** @return how large {@link #MOVED_PIXELS} are, per block of distance */
	private float movementPerDistance(Matrix4f projection) {
		float width = 2 / (Math.abs(projection.m00()) * passes.width());
		float height = 2 / (Math.abs(projection.m11()) * passes.height());
		return MOVED_PIXELS * Math.max(width, height);
	}

	/**
	 * @return how much closer to the light than the camera something can be and still be on its map. Many packs squeeze the map, so it only
	 * counts once something is not.
	 */
	float shadowDepth() {
		return feedback.isCutOff() ? passes.shadowDepth() : Float.MAX_VALUE;
	}

	void delete() {
		feedback.delete();
		stopwatch.delete();
	}
}
