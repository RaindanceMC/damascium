package de.raindancer118.damascium.engine;

import static org.lwjgl.opengl.GL45C.*;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.Arrays;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;

/**
 * Draws the rain of a picture both ways and counts the pixels that are not the same. {@code -Dduel.rainproof=true}, see docs/PROOF.md,
 * lemma 35.
 * As a ruler for what remains, ours is moved aside in turn by a part of a pixel that nobody can see.
 */
public final class RainProof {
	public static final boolean WANTED = Boolean.getBoolean("duel.rainproof");
	private static final String COUNT = """
			#version 450 core
			layout(local_size_x = 8, local_size_y = 8) in;
			layout(binding = 0, rgba8) readonly uniform image2D Before;
			layout(binding = 1, rgba8) readonly uniform image2D Ours;
			layout(binding = 2, rgba8) readonly uniform image2D Theirs;
			layout(binding = 9, std430) buffer Counts { uint rain, other, far; };
			void main() {
				ivec2 at = ivec2(gl_GlobalInvocationID.xy);
				if (any(greaterThanEqual(at, imageSize(Before)))) return;
				vec4 theirs = imageLoad(Theirs, at);
				vec4 apart = abs(imageLoad(Ours, at) - theirs);
				if (any(greaterThan(abs(imageLoad(Before, at) - theirs), vec4(0.5 / 255)))) atomicAdd(rain, 1);
				if (any(greaterThan(apart, vec4(0.5 / 255)))) atomicAdd(other, 1);
				if (any(greaterThan(apart, vec4(1.5 / 255)))) atomicAdd(far, 1);
			}
			""";

	private static int program;
	private static int counts;
	private static int before;
	private static int ours;
	private static int width;
	private static int height;
	private static boolean isWaiting;
	private static int pictures;
	private static final float[] SHIFTS = {0, 1 / 256F, 1 / 64F};
	private static final int IN_A_ROW = 100;
	private static final long[] SUMS = new long[3];
	private static final Matrix4f PROJECTION = new Matrix4f();

	private RainProof() {}

	private static int texture() {
		return glGetNamedFramebufferAttachmentParameteri(glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING), GL_COLOR_ATTACHMENT0,
				GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME);
	}

	private static void copy(int from, int to) {
		glCopyImageSubData(from, GL_TEXTURE_2D, 0, 0, 0, 0, to, GL_TEXTURE_2D, 0, 0, 0, 0, width, height, 1);
	}

	private static int picture() {
		int texture = glCreateTextures(GL_TEXTURE_2D);
		glTextureStorage2D(texture, 1, GL_RGBA8, width, height);
		return texture;
	}

	public static void begin() {
		finish();
		if (program == 0) {
			var target = Minecraft.getInstance().getMainRenderTarget();
			width = target.width;
			height = target.height;
			before = picture();
			ours = picture();
			counts = glCreateBuffers();
			glNamedBufferStorage(counts, 12, GL_DYNAMIC_STORAGE_BIT);
			int shader = glCreateShader(GL_COMPUTE_SHADER);
			glShaderSource(shader, COUNT);
			glCompileShader(shader);
			program = glCreateProgram();
			glAttachShader(program, shader);
			glLinkProgram(program);
			if (glGetProgrami(program, GL_LINK_STATUS) == 0) {
				throw new IllegalStateException(glGetShaderInfoLog(shader) + glGetProgramInfoLog(program));
			}
		}
		copy(texture(), before);
		PROJECTION.set(RenderSystem.getProjectionMatrix());
		RenderSystem.setProjectionMatrix(new Matrix4f().translation(2 * shift() / width, 0, 0).mul(PROJECTION),
				RenderSystem.getVertexSorting());
	}

	private static float shift() {
		return SHIFTS[pictures / IN_A_ROW % SHIFTS.length];
	}

	public static void moveBack() {
		RenderSystem.setProjectionMatrix(PROJECTION, RenderSystem.getVertexSorting());
	}

	/** Ours is there now. Takes it away again, so Minecraft can draw its own. */
	public static void drawn() {
		copy(texture(), ours);
		copy(before, texture());
		isWaiting = true;
	}

	public static void finish() {
		if (!isWaiting) {
			return;
		}
		isWaiting = false;
		int last = glGetInteger(GL_CURRENT_PROGRAM);
		glClearNamedBufferData(counts, GL_R32UI, GL_RED_INTEGER, GL_UNSIGNED_INT, (int[]) null);
		glBindImageTexture(0, before, 0, false, 0, GL_READ_ONLY, GL_RGBA8);
		glBindImageTexture(1, ours, 0, false, 0, GL_READ_ONLY, GL_RGBA8);
		glBindImageTexture(2, texture(), 0, false, 0, GL_READ_ONLY, GL_RGBA8);
		glBindBufferBase(GL_SHADER_STORAGE_BUFFER, 9, counts);
		glUseProgram(program);
		glMemoryBarrier(GL_ALL_BARRIER_BITS);
		glDispatchCompute((width + 7) / 8, (height + 7) / 8, 1);
		glMemoryBarrier(GL_ALL_BARRIER_BITS);
		glUseProgram(last);
		var found = new int[3];
		glGetNamedBufferSubData(counts, 0, found);
		for (int i = 0; i < 3; i++) {
			SUMS[i] += found[i];
		}
		if ((pictures + 1) % IN_A_ROW == 0) {
			System.out.printf(Locale.ROOT,
					"RAIN %d pictures, ours %.4f pixels aside, per picture %,.1f pixels with rain, %,.2f not the same, %,.2f by more than one step of 255%n",
					pictures + 1, shift(), SUMS[0] / (double) IN_A_ROW, SUMS[1] / (double) IN_A_ROW, SUMS[2] / (double) IN_A_ROW);
			Arrays.fill(SUMS, 0);
		}
		pictures++;
	}
}
