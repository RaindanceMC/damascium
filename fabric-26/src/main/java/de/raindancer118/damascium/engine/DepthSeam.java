package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.engine.GlState;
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

	private final Program begin = Program.draw("seam", "BEGIN");
	private final Program join = Program.draw("seam", "JOIN");
	private final Program end = Program.draw("seam");
	private final int empty = GL45C.glCreateVertexArrays();

	/** What was in a depth before {@link #hideBehind} wrote into it. */
	private int before;
	private int width;
	private int height;
	private final int hiding = GL45C.glCreateFramebuffers();

	private DepthSeam() {
		GL45C.glNamedFramebufferDrawBuffer(hiding, GL11C.GL_NONE);
	}

	public static DepthSeam get() {
		if (instance == null) {
			instance = new DepthSeam();
		}
		return instance;
	}

	/** @return a framebuffer for nothing but this depth */
	public static int framebuffer(int depthTexture) {
		int framebuffer = GL45C.glCreateFramebuffers();
		GL45C.glNamedFramebufferDrawBuffer(framebuffer, GL11C.GL_NONE);
		GL45C.glNamedFramebufferTexture(framebuffer, GL30C.GL_DEPTH_ATTACHMENT, depthTexture, 0);
		return framebuffer;
	}

	/** Nothing gets drawn any more where this depth has something. */
	void hideBehind(int depthTexture, int width, int height) {
		if (this.width != width || this.height != height) {
			this.width = width;
			this.height = height;
			GL11C.glDeleteTextures(before);
			before = GL45C.glCreateTextures(GL11C.GL_TEXTURE_2D);
			GL45C.glTextureStorage2D(before, 1, GL30C.GL_DEPTH_COMPONENT32F, width, height);
		}
		GL45C.glNamedFramebufferTexture(hiding, GL30C.GL_DEPTH_ATTACHMENT, depthTexture, 0);
		GlState._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, hiding);
		GL45C.glCopyTextureSubImage2D(before, 0, 0, 0, 0, 0, width, height);
		GlState._viewport(0, 0, width, height);
		pass(begin, before, Change.NONE, GL11C.GL_ALWAYS);
	}

	/** Writes a depth into another one, but only where it is nearer than what is there. */
	public void tell(int framebuffer, int depthTexture, Change change) {
		GlState._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, framebuffer);
		pass(end, depthTexture, change, GL11C.GL_LESS);
	}

	/**
	 * Writes 0 where something is nearby, otherwise how far away the rest is.
	 * @param change from the depth of the rest
	 */
	public void join(int framebuffer, int nearby, int rest, Change change) {
		GlState._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, framebuffer);
		join.use();
		join.set("Nearby", NEARBY_UNIT);
		show(NEARBY_UNIT, nearby);
		pass(join, rest, change, GL11C.GL_ALWAYS);
	}

	private void pass(Program program, int from, Change change, int test) {
		GlState._disableScissorTest();
		GlState._enableDepthTest();
		GlState._depthFunc(test);
		GlState._depthMask(true);
		GlState._colorMask(0);
		GlState._disableCull();
		program.use();
		program.set("Depth", UNIT);
		program.set("Change", change.scale(), change.shift());
		show(UNIT, from);
		GlState._glBindVertexArray(empty);
		GL11C.glDrawArrays(GL11C.GL_TRIANGLES, 0, 3);
		GlState._glBindVertexArray(0);
		GlState._colorMask(15);
		GlState._depthFunc(GL11C.GL_LEQUAL);
		GlState._enableCull();
	}

	private static void show(int unit, int texture) {
		GL45C.glBindTextureUnit(unit, texture);
		// Minecraft's own ones could be left there
		GL45C.glBindSampler(unit, 0);
	}
}
