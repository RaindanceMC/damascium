package de.raindancer118.damascium.duel;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL32C;
import org.lwjgl.opengl.GL45C;

/** Prints with what the disc of the sky is drawn, and how a few pixels change from step to step of that frame, once in a while. */
public final class SkyProbe {
	public static final boolean ON = Boolean.getBoolean("duel.sky");
	/** Places in the picture, in thousandths from the left and the top. */
	private static final int[][] PLACES = {{150, 50}, {500, 30}, {830, 90}, {890, 280}, {720, 400}};
	private static final int[] ABILITIES = {GL11C.GL_CULL_FACE, GL11C.GL_DEPTH_TEST, GL11C.GL_STENCIL_TEST, GL11C.GL_SCISSOR_TEST,
		GL11C.GL_BLEND, GL11C.GL_COLOR_LOGIC_OP, GL30C.GL_RASTERIZER_DISCARD, GL32C.GL_DEPTH_CLAMP, GL30C.GL_CLIP_DISTANCE0,
		GL30C.GL_CLIP_DISTANCE0 + 1, GL30C.GL_CLIP_DISTANCE0 + 2, GL30C.GL_CLIP_DISTANCE0 + 3, GL30C.GL_CLIP_DISTANCE0 + 4,
		GL30C.GL_CLIP_DISTANCE0 + 5};
	private static int frames;
	private static boolean probed;

	private SkyProbe() {}

	public static void beginFrame() {
		probed = ON && frames++ % 500 == 0;
	}

	public static boolean due() {
		return probed;
	}

	/** Prints colour and depth of some pixels of whatever is drawn to. */
	public static void mark(String step, Object what) {
		if (!probed) {
			return;
		}
		int target = GL11C.glGetInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING);
		int source = GL11C.glGetInteger(GL30C.GL_READ_FRAMEBUFFER_BINDING);
		var window = Minecraft.getInstance().getWindow();
		var text = new StringBuilder("DUEL sky step ").append(step).append(' ').append(what.toString().split(":")[0]).append(" target ")
				.append(target);
		GL30C.glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, target);
		var color = new int[1];
		var depth = new float[1];
		for (var place : PLACES) {
			int x = window.getWidth() * place[0] / 1000;
			int y = window.getHeight() * (1000 - place[1]) / 1000;
			GL11C.glReadPixels(x, y, 1, 1, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, color);
			GL11C.glReadPixels(x, y, 1, 1, GL11C.GL_DEPTH_COMPONENT, GL11C.GL_FLOAT, depth);
			text.append(String.format(" | %d %d %d %d at %.6f", color[0] & 0xFF, color[0] >> 8 & 0xFF, color[0] >> 16 & 0xFF,
					color[0] >>> 24, depth[0]));
		}
		GL30C.glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, source);
		System.out.println(text.append(" error ").append(GL11C.glGetError()));
	}

	/** Between the bind and the draw. */
	public static void report(ShaderInstance shader, int own) {
		int array = GL11C.glGetInteger(GL30C.GL_VERTEX_ARRAY_BINDING);
		var text = new StringBuilder("DUEL sky frame " + frames + " array " + array + " should be " + own + " shader " + shader.getName()
				+ " program " + shader.getId());
		if (array != 0) {
			tellAttributes(text);
			tellCorners(text);
			tellIndices(text);
		}
		text.append("\n  in use ").append(GL11C.glGetInteger(GL20C.GL_CURRENT_PROGRAM));
		tellUniforms(text, shader.getId());
		tellState(text);
		System.out.println(text);
	}

	private static void tellAttributes(StringBuilder text) {
		for (int i = 0; i < 6; i++) {
			if (GL20C.glGetVertexAttribi(i, GL20C.GL_VERTEX_ATTRIB_ARRAY_ENABLED) != 0) {
				text.append("\n  attribute ").append(i).append(" buffer ")
						.append(GL20C.glGetVertexAttribi(i, GL15C.GL_VERTEX_ATTRIB_ARRAY_BUFFER_BINDING))
						.append(" size ").append(GL20C.glGetVertexAttribi(i, GL20C.GL_VERTEX_ATTRIB_ARRAY_SIZE))
						.append(" stride ").append(GL20C.glGetVertexAttribi(i, GL20C.GL_VERTEX_ATTRIB_ARRAY_STRIDE));
			}
		}
	}

	private static void tellCorners(StringBuilder text) {
		int buffer = GL20C.glGetVertexAttribi(0, GL15C.GL_VERTEX_ATTRIB_ARRAY_BUFFER_BINDING);
		if (buffer != 0 && GL15C.glIsBuffer(buffer)) {
			int size = GL45C.glGetNamedBufferParameteri(buffer, GL15C.GL_BUFFER_SIZE);
			var data = new float[Math.min(30, size / 4)];
			if (data.length > 0) {
				GL45C.glGetNamedBufferSubData(buffer, 0, data);
			}
			text.append("\n  bytes ").append(size).append(' ').append(Arrays.toString(data));
		}
	}

	private static void tellIndices(StringBuilder text) {
		int indices = GL11C.glGetInteger(GL15C.GL_ELEMENT_ARRAY_BUFFER_BINDING);
		text.append("\n  indices ").append(indices);
		if (indices != 0 && GL15C.glIsBuffer(indices)) {
			int size = GL45C.glGetNamedBufferParameteri(indices, GL15C.GL_BUFFER_SIZE);
			var data = new int[Math.min(8, size / 4)];
			GL45C.glGetNamedBufferSubData(indices, 0, data);
			text.append(" bytes ").append(size);
			Arrays.stream(data).forEach(value -> text.append(' ').append(Integer.toHexString(value)));
		}
		var shared = RenderSystem.getSequentialBuffer(VertexFormat.Mode.TRIANGLE_FAN);
		text.append(" shared type ").append(shared.type()).append(" enough ").append(shared.hasStorage(10));
	}

	private static void tellUniforms(StringBuilder text, int program) {
		for (var name : List.of("FogStart", "FogEnd", "FogColor", "FogShape", "ColorModulator", "ModelViewMat", "ProjMat")) {
			int at = GL20C.glGetUniformLocation(program, name);
			var value = new float[16];
			if (at >= 0 && name.equals("FogShape")) {
				value[0] = GL20C.glGetUniformi(program, at);
			} else if (at >= 0) {
				GL20C.glGetUniformfv(program, at, value);
			}
			text.append("\n  ").append(name).append(' ').append(at).append(' ').append(Arrays.toString(value));
		}
	}

	/** What is switched on, and what Minecraft believes about colour and fog. */
	private static void tellState(StringBuilder text) {
		text.append("\n  on");
		for (int ability : ABILITIES) {
			if (GL11C.glIsEnabled(ability)) {
				text.append(' ').append(Integer.toHexString(ability));
			}
		}
		var four = new int[4];
		GL11C.glGetIntegerv(GL11C.GL_VIEWPORT, four);
		text.append(" viewport ").append(Arrays.toString(four));
		GL11C.glGetIntegerv(GL11C.GL_COLOR_WRITEMASK, four);
		text.append(" mask ").append(Arrays.toString(four));
		text.append("\n  color ").append(Arrays.toString(RenderSystem.getShaderColor())).append(" fog ")
				.append(RenderSystem.getShaderFogStart()).append(' ').append(RenderSystem.getShaderFogEnd()).append(' ')
				.append(RenderSystem.getShaderFogShape()).append(' ').append(Arrays.toString(RenderSystem.getShaderFogColor()));
		text.append("\n  depth test ").append(GL11C.glGetInteger(GL11C.GL_DEPTH_FUNC)).append(" error ").append(GL11C.glGetError());
	}
}
