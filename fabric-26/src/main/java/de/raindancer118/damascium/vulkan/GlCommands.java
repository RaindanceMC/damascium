package de.raindancer118.damascium.vulkan;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import de.raindancer118.damascium.engine.GlState;
import java.nio.ByteBuffer;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.opengl.GL42C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.system.MemoryStack;

/** Work for OpenGL, which keeps it in order by itself but for what shaders write. */
final class GlCommands extends ComputeCommands {
	private static final int STEPS = GL43C.GL_SHADER_STORAGE_BARRIER_BIT | GL42C.GL_COMMAND_BARRIER_BIT | GL42C.GL_BUFFER_UPDATE_BARRIER_BIT
			| GL42C.GL_UNIFORM_BARRIER_BIT;

	private final GlCard card;
	private GlShader current;

	GlCommands(GlCard card) {
		this.card = card;
	}

	private GlShader.Filled prepare(ComputeShader.Bound bound, int[] pushed) {
		var filled = (GlShader.Filled) bound;
		var kernel = filled.kernel();
		kernel.check(pushed);
		if (current != kernel) {
			GlState._glUseProgram(kernel.program);
			current = kernel;
		}
		filled.bind();
		if (pushed.length > 0) {
			card.push(pushed);
		}
		return filled;
	}

	@Override
	public void run(ComputeShader.Bound kernel, int x, int y, int z, int... pushed) {
		var filled = prepare(kernel, pushed);
		GL43C.glDispatchCompute(x, y, z);
		filled.release();
	}

	@Override
	public void runAsTold(ComputeShader.Bound kernel, GpuBuffer groups, long offset, int... pushed) {
		var filled = prepare(kernel, pushed);
		GL15C.glBindBuffer(GL43C.GL_DISPATCH_INDIRECT_BUFFER, GlCard.handle(groups));
		GL43C.glDispatchComputeIndirect(offset);
		filled.release();
		GL15C.glBindBuffer(GL43C.GL_DISPATCH_INDIRECT_BUFFER, 0);
	}

	@Override
	public void write(GpuBuffer to, long offset, ByteBuffer data) {
		GL15C.glBindBuffer(GL31C.GL_COPY_WRITE_BUFFER, GlCard.handle(to));
		GL15C.glBufferSubData(GL31C.GL_COPY_WRITE_BUFFER, offset, data);
		GL15C.glBindBuffer(GL31C.GL_COPY_WRITE_BUFFER, 0);
	}

	@Override
	public void fill(GpuBuffer buffer, long offset, long length, int value) {
		if (length == 0) {
			return;
		}
		GL15C.glBindBuffer(GL31C.GL_COPY_WRITE_BUFFER, GlCard.handle(buffer));
		try (var stack = MemoryStack.stackPush()) {
			GL43C.glClearBufferSubData(GL31C.GL_COPY_WRITE_BUFFER, GL30C.GL_R32UI, offset, length, GL30C.GL_RED_INTEGER,
					GL30C.GL_UNSIGNED_INT, stack.ints(value));
		}
		GL15C.glBindBuffer(GL31C.GL_COPY_WRITE_BUFFER, 0);
	}

	@Override
	public void copy(GpuBuffer from, long fromOffset, GpuBuffer to, long toOffset, long length) {
		GL15C.glBindBuffer(GL31C.GL_COPY_READ_BUFFER, GlCard.handle(from));
		GL15C.glBindBuffer(GL31C.GL_COPY_WRITE_BUFFER, GlCard.handle(to));
		GL31C.glCopyBufferSubData(GL31C.GL_COPY_READ_BUFFER, GL31C.GL_COPY_WRITE_BUFFER, fromOffset, toOffset, length);
		GL15C.glBindBuffer(GL31C.GL_COPY_READ_BUFFER, 0);
		GL15C.glBindBuffer(GL31C.GL_COPY_WRITE_BUFFER, 0);
	}

	@Override
	public void barrier() {
		GL42C.glMemoryBarrier(STEPS);
	}

	@Override
	public void finish() {
		if (current != null) {
			GL42C.glMemoryBarrier(STEPS | GL42C.GL_TEXTURE_FETCH_BARRIER_BIT);
			// Whoever draws next binds its own
			GlState._glUseProgram(0);
		}
	}
}
