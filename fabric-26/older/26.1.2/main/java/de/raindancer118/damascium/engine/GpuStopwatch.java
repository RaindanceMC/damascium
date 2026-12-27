package de.raindancer118.damascium.engine;

import com.mojang.renderpearl.api.device.GpuDevice;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL33C;

/** How long the graphics card takes for a part of the frame, told some frames later so that nobody waits. */
final class GpuStopwatch implements AutoCloseable {
	/** Gets the times, some frames late. */
	interface Listener {
		/** @param second which of two ways the frame went, as told to {@link GpuStopwatch#start} */
		void took(boolean second, long nanos);
	}

	private final PackStopwatch clock;

	private GpuStopwatch(Listener listener) {
		clock = new PackStopwatch(listener);
	}

	/** @return null if the graphics card has no clock */
	static GpuStopwatch create(GpuDevice device, Listener listener) {
		return GL33C.glGetQueryi(GL33C.GL_TIMESTAMP, GL15C.GL_QUERY_COUNTER_BITS) > 0 ? new GpuStopwatch(listener) : null;
	}

	/** Leaves this frame out if the graphics card is too far behind. */
	void start(boolean second) {
		clock.start(second);
	}

	/** May be in another pass, if it comes later in the same frame. */
	void stop() {
		clock.stop();
	}

	@Override
	public void close() {
		clock.close();
	}
}
