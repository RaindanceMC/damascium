package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.systems.RenderSystem;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL32C;
import org.lwjgl.opengl.GL42C;
import org.lwjgl.opengl.GL44C;
import org.lwjgl.opengl.GL45C;

/**
 * What the programs of a shader pack do to the corners of the terrain, as told by the corners themselves. They may move them: leaves in the
 * wind, or the whole picture by a part of a pixel. The culling allows for {@link #movement} blocks and for {@link #tilt}, and corners
 * report before that is too little. The answers arrive some frames later, nobody ever waits for the graphics card. See docs/PROOF.md, lemma
 * 8 and 41.
 */
final class CornerFeedback {
	/** How far the farthest corner moved in 1/1024 blocks, whether one was too far from the light for its map, and two gaps. */
	private static final int HEAD_BYTES = 16;
	private static final int REPORT_BYTES = HEAD_BYTES + FaceTilt.BYTES;
	/** From the quads that write in one frame to those of the next. */
	private static final int TURN = 3079;
	/** Whoever climbs out of a deep cave is up again after a while. */
	private static final long CUT_OFF_NANOS = 10_000_000_000L;

	/** Packs smooth edges by moving the picture by up to half a pixel per frame. */
	private static final float MOVED_PIXELS = 2;
	/** Allow for so many times what was seen. */
	private static final float SPARE = 1.5F;

	/** Farther than any corner in reach is away. */
	private static final float ANYWHERE = 1E6F;

	private static final float AT_FIRST = 0.25F;

	/** How many blocks a pack may move a corner. */
	float movement = AT_FIRST;
	final FaceTilt tilt = new FaceTilt();
	private int turn;
	private boolean isCutOff;
	private long lastCutOff;

	private final Buffer reports = new Buffer(REPORT_BYTES);
	private final int copy = GL45C.glCreateBuffers();
	/** Of {@link #copy}. It stays mapped, because asking for a value would wait for everything that is queued. */
	private final ByteBuffer answer;
	/** Signals that the copy is there, 0 without one on its way. */
	private long fence;

	CornerFeedback() {
		reports.clear();
		int flags = GL44C.GL_MAP_READ_BIT | GL44C.GL_MAP_PERSISTENT_BIT | GL44C.GL_MAP_COHERENT_BIT;
		GL45C.glNamedBufferStorage(copy, REPORT_BYTES, flags);
		answer = GL45C.glMapNamedBufferRange(copy, 0, REPORT_BYTES, flags);
		if (answer == null) {
			throw new IllegalStateException("The graphics card shares no memory");
		}
	}

	/** Lets the next draws report to the storage buffer with this number. */
	void bind(int binding) {
		reports.bindStorage(binding);
	}

	/**
	 * @return how far a corner has to move to report it. Not all the way, so that {@link #movement} has grown before anything gets there.
	 */
	float reported() {
		return movement / SPARE;
	}

	/** @return how many blocks to allow for from now on, if one of the corners has moved by so many */
	static float allowed(float movement, float farthest) {
		return Math.max(movement, SPARE * farthest);
	}

	/**
	 * Before a draw: lets the corners find out how far they were moved.
	 * @param width of the picture in pixels
	 */
	void ask(Program program, int layer, Viewpoint viewpoint, int width, int height) {
		var viewProjection = viewpoint.viewProjection(new Matrix4f());
		program.set("damascium_Back", viewProjection.invert(new Matrix4f()));
		program.set("damascium_Reported", reported(), movementPerDistance(viewpoint.projection(), width, height));
		if (layer < Layer.OPAQUE) {
			program.set("damascium_Straight", withoutDepth(viewProjection).invert());
			program.set("damascium_Turn", turn);
			program.set("damascium_Layer", layer);
		}
	}

	/** @return the matrix from a place to x, y and w of what it is multiplied to, and 1 */
	private static Matrix4f withoutDepth(Matrix4f viewProjection) {
		return viewProjection.setRow(2, viewProjection.getRow(3, new Vector4f())).setRow(3, new Vector4f(0, 0, 0, 1));
	}

	/**
	 * Forgets what was seen, another pack comes.
	 *
	 * @param reshapes whether it makes triangles of its own behind the corners, so that anything could be visible. See docs/PROOF.md, lemma 8
	 */
	void restart(boolean reshapes) {
		movement = reshapes ? ANYWHERE : AT_FIRST;
		tilt.restart(reshapes);
	}

	/** Tells the culling how far the pack may move and turn what it tests. */
	void allowMovement(Program culling, Matrix4f projection, int width, int height) {
		culling.set("Loose", movement, movementPerDistance(projection, width, height));
		culling.set("Tilt", tilt.of(Layer.SOLID), tilt.of(Layer.MIPPED), tilt.of(Layer.CUTOUT));
	}

	/** @return how large {@link #MOVED_PIXELS} are, per block of distance */
	private static float movementPerDistance(Matrix4f projection, int width, int height) {
		return MOVED_PIXELS * Math.max(2 / (Math.abs(projection.m00()) * width), 2 / (Math.abs(projection.m11()) * height));
	}

	/** Once per frame, after the draws. */
	void update() {
		RenderSystem.assertOnRenderThread();
		turn = (turn + TURN) % FaceTilt.SPACING;
		if (fence == 0) {
			GL42C.glMemoryBarrier(GL42C.GL_BUFFER_UPDATE_BARRIER_BIT);
			GL45C.glCopyNamedBufferSubData(reports.id(), copy, 0, 0, REPORT_BYTES);
			reports.clear();
			fence = GL32C.glFenceSync(GL32C.GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
			return;
		}
		int state = GL32C.glClientWaitSync(fence, 0, 0);
		if (state == GL32C.GL_ALREADY_SIGNALED || state == GL32C.GL_CONDITION_SATISFIED) {
			GL32C.glDeleteSync(fence);
			fence = 0;
			read(answer.getInt(0) / 1024F, answer.getInt(4) != 0, System.nanoTime());
			tilt.read(answer.slice(HEAD_BYTES, FaceTilt.BYTES).order(ByteOrder.nativeOrder()));
		}
	}

	private void read(float farthest, boolean isAnyCutOff, long now) {
		movement = allowed(movement, farthest);
		if (isAnyCutOff) {
			isCutOff = true;
			lastCutOff = now;
		} else if (isCutOff && now - lastCutOff > CUT_OFF_NANOS) {
			isCutOff = false;
		}
	}

	/** @return whether something was too far away from the light lately to be on its map */
	boolean isCutOff() {
		return isCutOff;
	}

	void delete() {
		if (fence != 0) {
			GL32C.glDeleteSync(fence);
		}
		reports.delete();
		GL45C.glDeleteBuffers(copy);
	}
}
