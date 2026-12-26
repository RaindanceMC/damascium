package de.raindancer118.damascium.engine;

import java.nio.ByteBuffer;
import org.lwjgl.opengl.GL32C;
import org.lwjgl.opengl.GL42C;
import org.lwjgl.opengl.GL44C;
import org.lwjgl.opengl.GL45C;

/** Numbers that shaders have written, on their way to the game. They arrive some frames later, nobody ever waits for the graphics card. */
final class ReadBack {
	/** So many looks without a stamp, and the fence is asked after all. */
	private static final int PATIENCE = 16;

	private final int bytes;
	private final int copy = GL45C.glCreateBuffers();
	/** Of {@link #copy}. It stays mapped, because asking for a value would wait for everything that is queued. */
	private final ByteBuffer answer;
	/** Signals that the copy is there, 0 without one on its way. */
	private long fence;
	/** Behind the fence. Asking for that one instead makes the thread of the driver finish first. */
	private long stamp;
	private int unanswered;

	ReadBack(int bytes) {
		this.bytes = bytes;
		int flags = GL44C.GL_MAP_READ_BIT | GL44C.GL_MAP_PERSISTENT_BIT | GL44C.GL_MAP_COHERENT_BIT;
		GL45C.glNamedBufferStorage(copy, bytes, flags);
		answer = GL45C.glMapNamedBufferRange(copy, 0, bytes, flags);
		if (answer == null) {
			throw new IllegalStateException("The graphics card shares no memory");
		}
	}

	/** Sends what is in there now. Not before the last answer is {@link #take taken}. */
	void ask(Buffer source) {
		GL42C.glMemoryBarrier(GL42C.GL_BUFFER_UPDATE_BARRIER_BIT);
		GL45C.glCopyNamedBufferSubData(source.id(), copy, 0, 0, bytes);
		fence = GL32C.glFenceSync(GL32C.GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
		stamp = GpuClock.stamp();
		unanswered = 0;
	}

	boolean isAsked() {
		return fence != 0;
	}

	/** @return what has arrived, until the next {@link #ask}. Null if it is not there yet */
	ByteBuffer take() {
		if (!GpuClock.isKnown(stamp) && (++unanswered <= PATIENCE || !isSignaled())) {
			return null;
		}
		GL32C.glDeleteSync(fence);
		fence = 0;
		return answer;
	}

	private boolean isSignaled() {
		int state = GL32C.glClientWaitSync(fence, 0, 0);
		return state == GL32C.GL_ALREADY_SIGNALED || state == GL32C.GL_CONDITION_SATISFIED;
	}

	void delete() {
		if (fence != 0) {
			GL32C.glDeleteSync(fence);
		}
		GL45C.glDeleteBuffers(copy);
	}
}
