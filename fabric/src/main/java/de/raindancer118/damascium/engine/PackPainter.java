package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.shading.TerrainPasses;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL32C;
import org.lwjgl.opengl.GL42C;
import org.lwjgl.opengl.GL44C;
import org.lwjgl.opengl.GL45C;
import org.lwjgl.system.MemoryUtil;

/**
 * Draws terrain with the programs of a shader pack. They may move the corners: leaves in the wind, or the whole picture by a
 * part of a pixel. The culling allows for {@link #loose} blocks, and every drawn corner reports if that was too little.
 */
final class PackPainter {
	private static final RenderType[] TYPES = {RenderType.solid(), RenderType.cutoutMipped(), RenderType.cutout(), RenderType.translucent(),
		RenderType.tripwire()};
	/** Packs smooth edges by moving the picture by up to half a pixel per frame. */
	private static final float LOOSE_PIXELS = 2;

	/** Known before other threads ask for the texts, because only the render thread can find out. */
	private static final String TEXELS = CornerViews.isTexture() ? "#define DAMASCIUM_TEXELS\n" : "";

	static {
		TerrainPasses.provide(PackPainter::inputs);
	}

	/** Depth and color in one go, or first all depth and then the colors of what is in front */
	enum Step {
		BOTH, DEPTH, COLOR
	}

	final TerrainPasses passes;
	private final Map<Integer, Program> programs = new HashMap<>();
	private static final int REPORT_BYTES = 8;
	/** Whoever climbs out of a deep cave is up again after a while. */
	private static final long CUT_NANOS = 10_000_000_000L;

	private final Buffer moved = new Buffer(REPORT_BYTES);
	private final int report = GL45C.glCreateBuffers();
	/** Stays mapped, because asking for a value would wait for everything that is queued */
	private final long answer;
	private long reported;
	private final Trial trial = new Trial();
	private final GpuStopwatch stopwatch = new GpuStopwatch(trial::took);
	float loose = 0.25F;
	private boolean isCut;
	private long lastCut;

	PackPainter(TerrainPasses passes) {
		this.passes = passes;
		moved.clear();
		int flags = GL44C.GL_MAP_READ_BIT | GL44C.GL_MAP_PERSISTENT_BIT | GL44C.GL_MAP_COHERENT_BIT;
		GL45C.glNamedBufferStorage(report, REPORT_BYTES, flags);
		answer = GL45C.nglMapNamedBufferRange(report, 0, REPORT_BYTES, flags);
		if (answer == MemoryUtil.NULL) {
			throw new IllegalStateException("The graphics card shares no memory");
		}
	}

	/** Loads the class, and with that the inputs are there. */
	static void introduce() {}

	static String inputs(int layer, boolean shadow) {
		return TEXELS + (shadow ? "#define DAMASCIUM_SHADOW\n" : "") + (!shadow && layer < Layer.OPAQUE ? "#define DAMASCIUM_LISTED\n" : "")
				+ ShaderTexts.read("pack.glsl");
	}

	/**
	 * Binds everything but what the buffers of the draws are.
	 * @return null if the pack leaves this layer out
	 */
	Program begin(int layer, Step step, Matrix4f view, Matrix4f projection, Vec3 camera) {
		TYPES[layer].setupRenderState();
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
		int x = (int) Math.floor(camera.x);
		int y = (int) Math.floor(camera.y);
		int z = (int) Math.floor(camera.z);
		program.set("damascium_CameraBlock", x, y, z);
		program.set("damascium_CameraOffset", (float) (camera.x - x), (float) (camera.y - y), (float) (camera.z - z));
		if (!passes.isShadow()) {
			program.set("damascium_Back", projection.mul(view, new Matrix4f()).invert());
			program.set("damascium_Loose", loose, perDistance(projection));
		}
		moved.bindStorage(TerrainPasses.FIRST_STORAGE + 5);
		return program;
	}

	void end(int layer) {
		RenderSystem.colorMask(true, true, true, true);
		RenderSystem.depthMask(true);
		passes.end();
		TYPES[layer].clearRenderState();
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
	}

	void loosen(Program program, Matrix4f projection) {
		program.set("Loose", loose, perDistance(projection));
	}

	/** How large the allowed pixels are, per block of distance */
	private float perDistance(Matrix4f projection) {
		float width = 2 / (Math.abs(projection.m00()) * passes.width());
		float height = 2 / (Math.abs(projection.m11()) * passes.height());
		return LOOSE_PIXELS * Math.max(width, height);
	}

	/** Reads what the corners of an earlier frame reported, without ever waiting for the graphics card. */
	void listen() {
		RenderSystem.assertOnRenderThread();
		if (reported == 0) {
			GL42C.glMemoryBarrier(GL42C.GL_BUFFER_UPDATE_BARRIER_BIT);
			GL45C.glCopyNamedBufferSubData(moved.id(), report, 0, 0, REPORT_BYTES);
			moved.clear();
			reported = GL32C.glFenceSync(GL32C.GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
			return;
		}
		int state = GL32C.glClientWaitSync(reported, 0, 0);
		if (state != GL32C.GL_ALREADY_SIGNALED && state != GL32C.GL_CONDITION_SATISFIED) {
			return;
		}
		GL32C.glDeleteSync(reported);
		reported = 0;
		float way = MemoryUtil.memGetInt(answer) / 1024F;
		if (way > loose) {
			loose = 1.5F * way;
		}
		long now = System.nanoTime();
		if (MemoryUtil.memGetInt(answer + 4) != 0) {
			isCut = true;
			lastCut = now;
		} else if (isCut && now - lastCut > CUT_NANOS) {
			isCut = false;
		}
	}

	/**
	 * @return how much closer to the light than the camera something can be and still be on its map. Many packs squeeze the map, so it only
	 * counts once something is not.
	 */
	float shadowDepth() {
		return isCut ? passes.shadowDepth() : Float.MAX_VALUE;
	}

	void delete() {
		if (reported != 0) {
			GL32C.glDeleteSync(reported);
		}
		moved.delete();
		GL45C.glDeleteBuffers(report);
		stopwatch.delete();
	}
}
