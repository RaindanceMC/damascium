package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.shading.TerrainPasses;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11C;

/** Prepares the programs of a shader pack to draw terrain with, and finds out which order of the draws is faster with them. */
final class PackPainter {
	/** Depth and color in one go, or first all depth and then the colors of what is in front. */
	enum Step {
		BOTH, DEPTH, COLOR
	}

	/** Where the corners report, after the five storage buffers that pack.glsl reads. */
	static final int FEEDBACK_BINDING = TerrainPasses.FIRST_STORAGE + 5;
	/** Known before other threads ask for the texts, because only the render thread can find out. */
	private static final String TEXELS = CornerViews.isTexture() ? "#define DAMASCIUM_TEXELS\n" : "";

	static {
		TerrainPasses.provide(PackPainter::inputs);
	}

	TerrainPasses passes;
	final CornerFeedback feedback = new CornerFeedback();
	private final Map<Integer, Program> programs = new HashMap<>();
	private final Trial trial = new Trial();
	private final GpuStopwatch stopwatch = new GpuStopwatch(trial::took);

	PackPainter(TerrainPasses passes) {
		this.passes = passes;
	}

	/** Goes on with a pack that needs the same meshes. The numbers of the old programs may already belong to its own. */
	void follow(TerrainPasses next) {
		passes = next;
		programs.clear();
		feedback.restart(next.reshapes());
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
		return text.append(ShaderTexts.whole("pack.glsl")).toString();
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
			RenderSystem.depthFunc(GL11C.GL_EQUAL);
		}
		if (id == 0) {
			return null;
		}
		var program = programs.computeIfAbsent(id, Program::of);
		viewpoint.setCamera(program, "damascium_CameraBlock", "damascium_CameraOffset");
		if (!passes.isShadow()) {
			feedback.knowShift(passes.shift() != null);
			feedback.ask(program, layer, viewpoint, passes.width(), passes.height());
		}
		feedback.bind(FEEDBACK_BINDING);
		return program;
	}

	void end(int layer) {
		RenderSystem.colorMask(true, true, true, true);
		RenderSystem.depthMask(true);
		RenderSystem.depthFunc(GL11C.GL_LEQUAL);
		passes.end();
		Layer.type(layer).clearRenderState();
	}

	/** @return whether this frame draws the depth of the terrain before its colors. See docs/PROOF.md, lemma 10 */
	boolean startOpaque(Matrix4f view) {
		if (passes.reshapes()) {
			feedback.restart(true);
		}
		feedback.beginPicture();
		if (passes.drawsHorizon()) {
			FarTerrain.get().edge.beginPicture(passes.shift() != null || feedback.isShaken());
		}
		trial.look(view);
		boolean depthFirst = passes.hasDepth() && trial.second();
		if (trial.wantsTime()) {
			stopwatch.start(depthFirst);
		}
		return depthFirst;
	}

	/** See {@link NearEdge#raise}, until {@link #lowerEdge}. */
	void raiseEdge(int sections, Viewpoint viewpoint) {
		if (passes.drawsHorizon()) {
			FarTerrain.get().edge.raise(sections, passes.depthTexture(), passes.width(), passes.height(), viewpoint);
		}
	}

	void lowerEdge() {
		if (passes.drawsHorizon()) {
			FarTerrain.get().edge.lower(passes.depthBehind());
		}
	}

	void stopOpaque() {
		stopwatch.stop();
		feedback.update();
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
	}
}
