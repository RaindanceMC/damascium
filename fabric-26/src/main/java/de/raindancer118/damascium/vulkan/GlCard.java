package de.raindancer118.damascium.vulkan;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.backend.opengl.GlBuffer;
import com.mojang.renderpearl.backend.opengl.GlDevice;
import com.mojang.renderpearl.frontend.FrontendGpuDevice;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.opengl.GL43C;

/** The one with OpenGL 4.3. Whoever wants something from it has to be on the thread that draws. */
final class GlCard extends ComputeDevice {
	/** Where kernels find what comes with every run. Minecraft counts up from 0. */
	static final int PUSHED = 15;
	static final int MOST_PUSHED = 128;
	/** The highest slot in use is 9, and pick has nine buffers. OpenGL only promises eight, but every driver has more. */
	private static final int SLOTS = 10;
	private static final int BUFFERS = 9;

	private static GlCard last;

	private final GpuDevice device;
	private final int subpixelBits;
	private final long largestStorage;
	private final int texels;
	private final int pushed;

	private GlCard(GpuDevice device) {
		this.device = device;
		subpixelBits = GL15C.glGetInteger(GL15C.GL_SUBPIXEL_BITS);
		largestStorage = Math.max(GL43C.glGetInteger64(GL43C.GL_MAX_SHADER_STORAGE_BLOCK_SIZE), 0);
		texels = GL15C.glGetInteger(GL31C.GL_MAX_TEXTURE_BUFFER_SIZE);
		pushed = GL15C.glGenBuffers();
		GL15C.glBindBuffer(GL31C.GL_UNIFORM_BUFFER, pushed);
		GL15C.glBufferData(GL31C.GL_UNIFORM_BUFFER, MOST_PUSHED, GL15C.GL_STREAM_DRAW);
		GL15C.glBindBuffer(GL31C.GL_UNIFORM_BUFFER, 0);
	}

	/** @return null with anything else or if it is too old, see {@link ComputeDevice#of} */
	static GlCard open(GpuDevice device) {
		if (last == null || last.device != device) {
			last = device instanceof FrontendGpuDevice frontend && frontend.backend instanceof GlDevice && isAble() ? new GlCard(device)
					: null;
		}
		return last;
	}

	private static boolean isAble() {
		return Abilities.computes() && GL15C.glGetInteger(GL43C.GL_MAX_SHADER_STORAGE_BUFFER_BINDINGS) >= SLOTS
				&& GL15C.glGetInteger(GL43C.GL_MAX_COMPUTE_SHADER_STORAGE_BLOCKS) >= BUFFERS;
	}

	@Override
	public int subpixelBits() {
		return subpixelBits;
	}

	@Override
	public long largestStorage() {
		return largestStorage;
	}

	@Override
	public int texels() {
		return texels;
	}

	@Override
	public int draws() {
		return Integer.MAX_VALUE;
	}

	@Override
	public boolean startsAnywhere() {
		return Abilities.drawsIndirectly();
	}

	@Override
	public Memory memory() {
		return null;
	}

	@Override
	public GpuBuffer memory(String name, long size, int usage) {
		before.accept(size);
		return device.createBuffer(() -> name, usage | USAGE_STORAGE | GpuBuffer.USAGE_COPY_DST, size);
	}

	@Override
	public boolean hasPages() {
		return false;
	}

	@Override
	public GpuBuffer pages(String name, long most, int usage) {
		return null;
	}

	@Override
	public ComputeShader kernel(String name, String source, int pushed, ComputeShader.Slot... slots) {
		return new GlShader(name, source, pushed, slots);
	}

	@Override
	public ComputeCommands work() {
		return new GlCommands(this);
	}

	static int handle(GpuBuffer buffer) {
		if (buffer.isClosed()) {
			throw new IllegalStateException("A buffer that is gone");
		}
		return ((GlBuffer) buffer).handle();
	}

	void push(int[] values) {
		GL15C.glBindBuffer(GL31C.GL_UNIFORM_BUFFER, pushed);
		GL15C.glBufferSubData(GL31C.GL_UNIFORM_BUFFER, 0, values);
		GL31C.glBindBufferBase(GL31C.GL_UNIFORM_BUFFER, PUSHED, pushed);
	}
}
