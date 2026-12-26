package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.List;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL45C;

/** Puts together two depths of the same picture that begin and end at different distances. See docs/proof/horizon.md, 6 and 10. */
public final class DepthSeam {
	/**
	 * The way from one depth to another.
	 *
	 * @param scale of a depth from -1 to 1
	 * @param shift added to that, the result goes from 0 to 1
	 */
	public record Change(float scale, float shift) {
		/** Only for copying. */
		public static final Change NONE = new Change(0.5F, 0.5F);

		/** Both are perspectives, all planes are in blocks. */
		public static Change between(float near, float far, float otherNear, float otherFar) {
			double part = lastOf(otherNear, otherFar) / lastOf(near, far);
			return new Change((float) (0.5 * part), (float) (0.5 + 0.5 * (part * thirdOf(near, far) - thirdOf(otherNear, otherFar))));
		}

		/** What a perspective multiplies the way forward with. */
		private static double thirdOf(double near, double far) {
			return (far + near) / (near - far);
		}

		/** And what it adds to that. */
		private static double lastOf(double near, double far) {
			return 2 * far * near / (near - far);
		}
	}

	/** Where Minecraft's picture begins. */
	public static final float NEAR_OF_MINECRAFT = 0.05F;
	/** Beyond the texture units Minecraft keeps track of, and used by nobody at the same time. */
	private static final int UNIT = 15;
	private static final int NEARBY_UNIT = 14;

	/** Null until somebody needs it. */
	private static DepthSeam instance;

	private final Program begin = beginProgram();
	private final Program join = joinProgram();
	private final Program end = endProgram();
	private final int empty = GL45C.glCreateVertexArrays();

	private DepthSeam() {}

	public static DepthSeam get() {
		if (instance == null) {
			instance = new DepthSeam();
		}
		return instance;
	}

	private static Program beginProgram() {
		return Program.draw("seam", "BEGIN");
	}

	private static Program joinProgram() {
		return Program.draw("seam", "JOIN");
	}

	private static Program endProgram() {
		return Program.draw("seam");
	}

	/** @return in small steps what compiles the programs, see {@link ProgramPreparation} */
	static List<Runnable> preparation() {
		return List.of(DepthSeam::beginProgram, DepthSeam::joinProgram, DepthSeam::endProgram);
	}

	/** @return a framebuffer for nothing but this depth */
	public static int framebuffer(int depthTexture) {
		int framebuffer = GL45C.glCreateFramebuffers();
		GL45C.glNamedFramebufferDrawBuffer(framebuffer, GL11C.GL_NONE);
		GL45C.glNamedFramebufferTexture(framebuffer, GL30C.GL_DEPTH_ATTACHMENT, depthTexture, 0);
		return framebuffer;
	}

	/** Nothing gets drawn any more where the texture has something. The framebuffer is the caller's. */
	void hideBehind(int depthTexture) {
		pass(begin, depthTexture, Change.NONE, GL11C.GL_ALWAYS);
	}

	/** Writes what {@link #hideBehind} has not hidden. The framebuffer is the caller's. */
	void tell(int depthTexture, Change change) {
		pass(end, depthTexture, change, GL11C.GL_ALWAYS);
	}

	/** Likewise, but only where it is nearer than what is there. */
	public void tell(int framebuffer, int depthTexture, Change change) {
		GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, framebuffer);
		pass(end, depthTexture, change, GL11C.GL_LESS);
	}

	/**
	 * Writes 0 where something is nearby, otherwise how far away the rest is.
	 * @param change from the depth of the rest
	 */
	public void join(int framebuffer, int nearby, int rest, Change change) {
		GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, framebuffer);
		join.use();
		join.set("Nearby", NEARBY_UNIT);
		BufferTexture.show(NEARBY_UNIT, GL11C.GL_TEXTURE_2D, nearby);
		pass(join, rest, change, GL11C.GL_ALWAYS);
	}

	private void pass(Program program, int from, Change change, int test) {
		RenderSystem.enableDepthTest();
		RenderSystem.depthFunc(test);
		RenderSystem.depthMask(true);
		RenderSystem.colorMask(false, false, false, false);
		RenderSystem.disableCull();
		program.use();
		program.set("Depth", UNIT);
		program.set("Change", change.scale(), change.shift());
		BufferTexture.show(UNIT, GL11C.GL_TEXTURE_2D, from);
		TerrainRenderer.bindVertexArray(empty);
		GL11C.glDrawArrays(GL11C.GL_TRIANGLES, 0, 3);
		TerrainRenderer.release();
		RenderSystem.colorMask(true, true, true, true);
		RenderSystem.depthFunc(GL11C.GL_LEQUAL);
		RenderSystem.enableCull();
	}
}
