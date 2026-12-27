package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.pipeline.IndexType;
import com.mojang.renderpearl.backend.opengl.GlBuffer;
import com.mojang.renderpearl.backend.opengl.GlConst;
import com.mojang.renderpearl.backend.opengl.GlDevice;
import com.mojang.renderpearl.frontend.FrontendGpuDevice;
import de.raindancer118.damascium.engine.GlState;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL33C;
import org.lwjgl.opengl.GL40C;
import org.lwjgl.opengl.GL43C;

/** Draws past Minecraft, for the programs of a shader pack. */
final class DirectDraws {
	/** For draws with one attribute, the place that everything in the instance is counted from. */
	private static int places;

	private DirectDraws() {}

	/** Only with OpenGL. A player can choose Vulkan instead. */
	static boolean isPossible() {
		return ((FrontendGpuDevice) RenderSystem.getDevice()).backend instanceof GlDevice;
	}

	static int handle(GpuBuffer buffer) {
		return ((GlBuffer) buffer).handle();
	}

	/** @param first the byte where the place of the first instance starts, four whole numbers */
	static void draw(GpuBuffer instances, long first, GpuBufferSlice commands, GpuBuffer indices, IndexType indexType) {
		if (places == 0) {
			places = GlState._glGenVertexArrays();
		}
		GlState._glBindVertexArray(places);
		GL15C.glBindBuffer(GL15C.GL_ELEMENT_ARRAY_BUFFER, handle(indices));
		GL15C.glBindBuffer(GL15C.GL_ARRAY_BUFFER, handle(instances));
		GL20C.glEnableVertexAttribArray(0);
		GL30C.glVertexAttribIPointer(0, 4, GL11C.GL_INT, 0, first);
		GL33C.glVertexAttribDivisor(0, 1);
		GL15C.glBindBuffer(GL40C.GL_DRAW_INDIRECT_BUFFER, handle(commands.buffer()));
		GL43C.glMultiDrawElementsIndirect(GL11C.GL_TRIANGLES, GlConst.toGl(indexType), commands.offset(),
				(int) (commands.length() / SectionsInView.COMMAND_BYTES), SectionsInView.COMMAND_BYTES);
		GL15C.glBindBuffer(GL40C.GL_DRAW_INDIRECT_BUFFER, 0);
	}
}
