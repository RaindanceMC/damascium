package de.raindancer118.damascium.engine;

import java.nio.ByteBuffer;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.opengl.GL44C;
import org.lwjgl.opengl.GL45C;

/** A few numbers that shaders write with OpenGL. For everything larger there are Minecraft's own buffers. */
final class Buffer {
	private final int id = GL45C.glCreateBuffers();

	Buffer(long size) {
		GL45C.glNamedBufferStorage(id, size, GL44C.GL_DYNAMIC_STORAGE_BIT);
	}

	void clear() {
		GL45C.glClearNamedBufferData(id, GL30C.GL_R32UI, GL30C.GL_RED_INTEGER, GL30C.GL_UNSIGNED_INT, (ByteBuffer) null);
	}

	void bindStorage(int binding) {
		GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, binding, id);
	}

	int id() {
		return id;
	}

	void delete() {
		GL15C.glDeleteBuffers(id);
	}
}
