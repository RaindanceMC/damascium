package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.systems.RenderSystem;
import org.lwjgl.opengl.GL32C;
import org.lwjgl.opengl.GL42C;
import org.lwjgl.opengl.GL44C;
import org.lwjgl.opengl.GL45C;
import org.lwjgl.system.MemoryUtil;

/**
 * What the programs of a shader pack do to the corners of the terrain, as told by the corners themselves. They may move them: leaves in the
 * wind, or the whole picture by a part of a pixel. The culling allows for {@link #movement} blocks, and every drawn corner reports if that
 * was too little. The answers arrive some frames later, nobody ever waits for the graphics card. See docs/PROOF.md, lemma 8.
 */
final class CornerFeedback {
	/** How far the farthest corner moved in 1/1024 blocks, and whether one was too far from the light for its map. */
	private static final int REPORT_BYTES = 8;
	/** Whoever climbs out of a deep cave is up again after a while. */
	private static final long CUT_OFF_NANOS = 10_000_000_000L;

	/** How many blocks a pack may move a corner. Grows as soon as one moves farther. */
	float movement = 0.25F;
	private boolean isCutOff;
	private long lastCutOff;

	private final Buffer reports = new Buffer(REPORT_BYTES);
	private final int copy = GL45C.glCreateBuffers();
	/** Of {@link #copy}. It stays mapped, because asking for a value would wait for everything that is queued. */
	private final long answer;
	/** Signals that the copy is there, 0 without one on its way. */
	private long fence;

	CornerFeedback() {
		reports.clear();
		int flags = GL44C.GL_MAP_READ_BIT | GL44C.GL_MAP_PERSISTENT_BIT | GL44C.GL_MAP_COHERENT_BIT;
		GL45C.glNamedBufferStorage(copy, REPORT_BYTES, flags);
		answer = GL45C.nglMapNamedBufferRange(copy, 0, REPORT_BYTES, flags);
		if (answer == MemoryUtil.NULL) {
			throw new IllegalStateException("The graphics card shares no memory");
		}
	}

	/** Lets the next draws report to the storage buffer with this number. */
	void bind(int binding) {
		reports.bindStorage(binding);
	}

	/** Once per frame, after the draws. */
	void update() {
		RenderSystem.assertOnRenderThread();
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
			read(MemoryUtil.memGetInt(answer) / 1024F, MemoryUtil.memGetInt(answer + 4) != 0, System.nanoTime());
		}
	}

	private void read(float farthest, boolean isAnyCutOff, long now) {
		if (farthest > movement) {
			movement = 1.5F * farthest;
		}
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
