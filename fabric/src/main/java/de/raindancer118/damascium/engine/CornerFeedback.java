package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.systems.RenderSystem;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.opengl.GL32C;
import org.lwjgl.opengl.GL42C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.opengl.GL44C;
import org.lwjgl.opengl.GL45C;

/**
 * What the programs of a shader pack do to the corners of the terrain, as told by the corners themselves. They may move them: leaves in the
 * wind, or the whole picture by a part of a pixel. The culling allows for {@link CornerMovement} and for {@link #tilt}, and corners report
 * before that is too little. The answers arrive some frames later, nobody ever waits for the graphics card. See docs/PROOF.md, lemma 8 and
 * 41.
 */
final class CornerFeedback {
	/**
	 * How the picture is shifted, see shift.glsl. Then by layer how far the farthest corner moved in 1/1024 blocks and whether there was
	 * one, then whether one was too far from the light for its map, and three gaps.
	 */
	static final int HEAD_BYTES = 64;
	private static final int SHIFT_BYTES = 16;
	private static final int MOVED = 16;
	private static final int SHOWN = 32;
	private static final int CUT = 48;
	private static final int REPORT_BYTES = HEAD_BYTES + FaceTilt.BYTES;
	/** From the quads that write in one frame to those of the next. */
	private static final int TURN = 3079;
	/** Whoever climbs out of a deep cave is up again after a while. */
	private static final long CUT_OFF_NANOS = 10_000_000_000L;

	/** Packs smooth edges by moving the picture by up to half a pixel per frame. */
	private static final float MOVED_PIXELS = 2;
	/** Left if it is known by how much, which leaves the rounding. */
	private static final float KNOWN_PIXELS = 0.125F;

	/** Of the uniform block in depth.glsl. Some cards have no storage block left for it. */
	private static final int PROBE_BINDING = 1;
	/** The least and the most of a shift that nobody has found yet. */
	private static final int[] NOTHING_FOUND = {1 << 30, 1 << 30, -1 << 30, -1 << 30};
	/** Everything up to that may come from rounding. As in shift.glsl. */
	private static final int LEAST_SHIFT = 4096;
	/** How many blocks in front of the camera the probes are, and how far to the side for each of these. */
	private static final float[] PROBES = {4, 40, 400};
	private static final float ASIDE = 0.25F;

	/** So many frames without a stamp, and the fence is asked after all. */
	private static final int PATIENCE = 16;

	/** The same for all that are blended. */
	private static final int LAYERS = 4;

	final CornerMovement[] movements = {new CornerMovement(), new CornerMovement(), new CornerMovement(), new CornerMovement()};
	private final float[] allowed = new float[LAYERS];
	/** Whether the pack told how far it has shifted the picture. */
	private boolean knowsShift;
	final FaceTilt tilt = new FaceTilt();
	private int turn;
	private boolean isCutOff;
	private long lastCutOff;

	private boolean reshapes;
	private boolean isProbed;
	private boolean isShaken;

	private final Buffer reports = new Buffer(REPORT_BYTES);
	private final Buffer nothing = new Buffer(SHIFT_BYTES);
	private final int copy = GL45C.glCreateBuffers();
	/** Of {@link #copy}. It stays mapped, because asking for a value would wait for everything that is queued. */
	private final ByteBuffer answer;
	/** Signals that the copy is there, 0 without one on its way. */
	private long fence;
	/** Behind the fence. Asking for that one instead makes the thread of the driver finish first. */
	private long stamp;
	private int unanswered;

	CornerFeedback() {
		reports.clear();
		nothing.write(NOTHING_FOUND);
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

	/** @return how many blocks a pack may move a corner of any layer */
	float mostMovement() {
		float most = 0;
		for (var movement : movements) {
			most = Math.max(most, movement.allowed());
		}
		return most;
	}

	/**
	 * Before a draw: lets the corners find out how far they were moved.
	 * @param width of the picture in pixels
	 */
	void ask(Program program, int layer, Viewpoint viewpoint, int width, int height) {
		int kind = Math.min(layer, LAYERS - 1);
		program.set("damascium_Straight", withoutDepth(viewpoint.viewProjection(new Matrix4f())).invert());
		program.set("damascium_Reported", movements[kind].reported(), pixels(KNOWN_PIXELS, viewpoint.projection(), width, height),
				movementPerDistance(viewpoint.projection(), width, height));
		program.set("damascium_Layer", kind);
		if (layer < Layer.OPAQUE) {
			program.set("damascium_Turn", turn);
		}
	}

	/** Before the first draw of a picture. Until there is a {@link #probe}, it may be shifted in any way. */
	void beginPicture() {
		isProbed = false;
		GL42C.glMemoryBarrier(GL42C.GL_BUFFER_UPDATE_BARRIER_BIT);
		nothing.copyTo(reports, SHIFT_BYTES);
	}

	/**
	 * Lets a program say by how much it shifts the whole picture, in time for everything that comes after this. Only once per picture, all
	 * programs of a pack do it in the same way. The corners of the others find out if that is wrong.
	 *
	 * @param program is bound, with all that it reads
	 */
	void probe(Program program, Viewpoint viewpoint) {
		if (isProbed || knowsShift || reshapes) {
			return;
		}
		isProbed = true;
		var toWorld = viewpoint.view().invert(new Matrix4f());
		var probes = new Vector4f[PROBES.length];
		for (int i = 0; i < probes.length; i++) {
			probes[i] = toWorld.transform(new Vector4f(ASIDE * PROBES[i] * (i - 1), 0, -PROBES[i], 1));
		}
		program.set("damascium_Probes", probes);
		program.set("damascium_Unmoved", viewpoint.viewProjection(new Matrix4f()));
		program.set("damascium_Probing", 1);
		GL11C.glEnable(GL30C.GL_RASTERIZER_DISCARD);
		GL11C.glDrawArrays(GL11C.GL_POINTS, 0, probes.length);
		GL11C.glDisable(GL30C.GL_RASTERIZER_DISCARD);
		program.set("damascium_Probing", 0);
		GL42C.glMemoryBarrier(GL43C.GL_SHADER_STORAGE_BARRIER_BIT | GL42C.GL_UNIFORM_BARRIER_BIT);
	}

	/** @return the matrix from a place to x, y and w of what it is multiplied to, and 1 */
	private static Matrix4f withoutDepth(Matrix4f viewProjection) {
		return viewProjection.setRow(2, viewProjection.getRow(3, new Vector4f())).setRow(3, new Vector4f(0, 0, 0, 1));
	}

	/**
	 * Forgets what was seen, another pack comes.
	 *
	 * @param reshapes whether it makes triangles of its own behind the corners, so that anything could be visible. See docs/PROOF.md, lemma
	 * 8
	 */
	void restart(boolean reshapes) {
		this.reshapes = reshapes;
		isShaken = false;
		for (var movement : movements) {
			movement.restart(reshapes);
		}
		tilt.restart(reshapes);
	}

	/** Tells the culling how far the pack may move and turn what it tests. */
	void allowMovement(Program culling, Matrix4f projection, int width, int height) {
		for (int layer = 0; layer < LAYERS; layer++) {
			allowed[layer] = movements[layer].allowed();
		}
		culling.set("Loose", allowed);
		culling.set("LoosePerBlock", pixels(KNOWN_PIXELS, projection, width, height), movementPerDistance(projection, width, height));
		culling.set("IsProbed", isProbed ? 1 : 0);
		GL30C.glBindBufferRange(GL31C.GL_UNIFORM_BUFFER, PROBE_BINDING, reports.id(), 0, SHIFT_BYTES);
		culling.set("TiltReach", Float.MAX_VALUE);
		culling.set("Tilt", tilt.of(Layer.SOLID), tilt.of(Layer.MIPPED), tilt.of(Layer.CUTOUT));
	}

	/** @param known whether each {@link Viewpoint} says how far the pack shifts the picture */
	void knowShift(boolean known) {
		knowsShift = known;
	}

	/** @return how large the pixels are that everything may be moved by, per block of distance, if no {@link #probe} says more */
	float movementPerDistance(Matrix4f projection, int width, int height) {
		return pixels(knowsShift ? KNOWN_PIXELS : MOVED_PIXELS, projection, width, height);
	}

	private static float pixels(float count, Matrix4f projection, int width, int height) {
		return count * Math.max(2 / (Math.abs(projection.m00()) * width), 2 / (Math.abs(projection.m11()) * height));
	}

	/** Once per frame, after the draws. */
	void update() {
		RenderSystem.assertOnRenderThread();
		turn = (turn + TURN) % FaceTilt.SPACING;
		if (fence == 0) {
			GL42C.glMemoryBarrier(GL42C.GL_BUFFER_UPDATE_BARRIER_BIT);
			GL45C.glCopyNamedBufferSubData(reports.id(), copy, 0, 0, REPORT_BYTES);
			// The shift is still needed for what blends
			reports.clear(SHIFT_BYTES, REPORT_BYTES - SHIFT_BYTES);
			fence = GL32C.glFenceSync(GL32C.GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
			stamp = GpuClock.stamp();
			unanswered = 0;
			return;
		}
		if (GpuClock.isKnown(stamp) || ++unanswered > PATIENCE && isSignaled()) {
			GL32C.glDeleteSync(fence);
			fence = 0;
			isShaken |= isShift(answer.getInt(0)) || isShift(answer.getInt(4));
			for (int layer = 0; layer < LAYERS; layer++) {
				movements[layer].take(answer.getInt(MOVED + 4 * layer) / 1024F, answer.getInt(SHOWN + 4 * layer) != 0);
			}
			read(answer.getInt(CUT) != 0, System.nanoTime());
			tilt.read(answer.slice(HEAD_BYTES, FaceTilt.BYTES).order(ByteOrder.nativeOrder()));
		}
	}

	/** @param found along one axis, as in shift.glsl */
	private static boolean isShift(int found) {
		return Math.abs(found) > LEAST_SHIFT && found < NOTHING_FOUND[0];
	}

	/** @return whether the pack has shifted a picture yet, which it does to add up several of them */
	boolean isShaken() {
		return isShaken;
	}

	private boolean isSignaled() {
		int state = GL32C.glClientWaitSync(fence, 0, 0);
		return state == GL32C.GL_ALREADY_SIGNALED || state == GL32C.GL_CONDITION_SATISFIED;
	}

	private void read(boolean isAnyCutOff, long now) {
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
		nothing.delete();
		GL45C.glDeleteBuffers(copy);
	}
}
