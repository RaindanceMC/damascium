package de.raindancer118.damascium.duel;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.Arrays;
import net.minecraft.client.renderer.ShaderInstance;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL45C;

/** Prints with what the disc of the sky is drawn, once in a while. */
public final class SkyProbe {
	public static final boolean ON = Boolean.getBoolean("duel.sky");
	private static int frames;

	private SkyProbe() {
	}

	public static boolean due() {
		return ON && frames++ % 500 == 0;
	}

	/** Between the bind and the draw. */
	public static void report(ShaderInstance shader, int own) {
		int array = GL11C.glGetInteger(GL30C.GL_VERTEX_ARRAY_BINDING);
		var text = new StringBuilder("DUEL sky frame " + frames + " array " + array + " should be " + own + " shader " + shader.getName() + " program " + shader.getId());
		if (array != 0) {
			for (int i = 0; i < 6; i++) {
				if (GL20C.glGetVertexAttribi(i, GL20C.GL_VERTEX_ATTRIB_ARRAY_ENABLED) != 0) {
					text.append("\n  attribute ").append(i).append(" buffer ").append(GL20C.glGetVertexAttribi(i, GL15C.GL_VERTEX_ATTRIB_ARRAY_BUFFER_BINDING))
						.append(" size ").append(GL20C.glGetVertexAttribi(i, GL20C.GL_VERTEX_ATTRIB_ARRAY_SIZE))
						.append(" stride ").append(GL20C.glGetVertexAttribi(i, GL20C.GL_VERTEX_ATTRIB_ARRAY_STRIDE));
				}
			}
			int buffer = GL20C.glGetVertexAttribi(0, GL15C.GL_VERTEX_ATTRIB_ARRAY_BUFFER_BINDING);
			if (buffer != 0 && GL15C.glIsBuffer(buffer)) {
				int size = GL45C.glGetNamedBufferParameteri(buffer, GL15C.GL_BUFFER_SIZE);
				var data = new float[Math.min(30, size / 4)];
				if (data.length > 0) {
					GL45C.glGetNamedBufferSubData(buffer, 0, data);
				}
				text.append("\n  bytes ").append(size).append(' ').append(Arrays.toString(data));
			}
			text.append("\n  indices ").append(GL11C.glGetInteger(GL15C.GL_ELEMENT_ARRAY_BUFFER_BINDING));
		}
		text.append("\n  color ").append(Arrays.toString(RenderSystem.getShaderColor())).append(" fog ").append(RenderSystem.getShaderFogStart()).append(' ')
			.append(RenderSystem.getShaderFogEnd()).append(' ').append(RenderSystem.getShaderFogShape()).append(' ').append(Arrays.toString(RenderSystem.getShaderFogColor()));
		text.append("\n  cull ").append(GL11C.glIsEnabled(GL11C.GL_CULL_FACE)).append(" depth ").append(GL11C.glIsEnabled(GL11C.GL_DEPTH_TEST)).append(' ')
			.append(GL11C.glGetInteger(GL11C.GL_DEPTH_FUNC)).append(" blend ").append(GL11C.glIsEnabled(GL11C.GL_BLEND)).append(" error ").append(GL11C.glGetError());
		System.out.println(text);
	}
}
