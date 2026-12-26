package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.List;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL45C;

/**
 * Lets the terrain nearby end at another distance for every pixel, so that no line shows where far terrain sets in. While it is drawn, the
 * depth holds a wall that nothing behind it gets through. No shader of a pack has to know about that. See docs/proof/horizon.md, 6.
 */
public final class NearEdge {
	/** Beyond the texture units Minecraft keeps track of, and used by nobody at the same time. */
	private static final int UNIT = 15;
	private static final float[] NOWHERE = {0, 0, 0, 0};
	/** Moves the pattern to where it looks like a new one. After so many pictures it begins again. */
	private static final float STEP = 5.588238F;
	private static final int STEPS = 64;

	private final Matrix4f toScreen = new Matrix4f();
	private final Matrix4f fromScreen = new Matrix4f();
	private Program wall;
	private Program clear;
	private int empty;
	private int framebuffer;
	/** Where the wall is still all there is. */
	private int untouched;
	private int width;
	private int height;
	/** In blocks. */
	private double begin;
	private double end;
	private double sea;
	private boolean isWanted;
	private boolean isUp;
	private int step;

	NearEdge() {}

	private static Program wallProgram() {
		return Program.draw("edge");
	}

	private static Program clearProgram() {
		return Program.draw("edge", "CLEAR");
	}

	static List<Runnable> preparation() {
		return List.of(NearEdge::wallProgram, NearEdge::clearProgram);
	}

	/**
	 * From the next picture on it is there.
	 *
	 * @param begin how many blocks away from the camera the first pixels end
	 * @param end and the last ones
	 * @param sea how high the surface of all oceans is
	 */
	public void move(double begin, double end, double sea) {
		this.begin = begin;
		this.end = end;
		this.sea = sea;
		isWanted = true;
	}

	/** From the next picture on it is not there. */
	public void remove() {
		isWanted = false;
	}

	/**
	 * Once per picture.
	 * @param isShaken whether the pack adds up several pictures, so that the pattern should be another one each time
	 */
	void beginPicture(boolean isShaken) {
		step = isShaken ? (step + 1) % STEPS : 0;
	}

	/** Before terrain nearby is drawn into this depth. */
	void raise(int depthTexture, int width, int height, Viewpoint viewpoint) {
		if (!isWanted) {
			return;
		}
		fit(depthTexture, width, height);
		start();
		RenderSystem.colorMask(false, false, false, false);
		// What is there already may be nearer
		RenderSystem.depthFunc(GL11C.GL_LESS);
		viewpoint.projection().mul(viewpoint.view(), toScreen).invert(fromScreen);
		wall.use();
		wall.set("ToScreen", toScreen);
		wall.set("FromScreen", fromScreen);
		wall.set("ScreenSize", (float) width, (float) height);
		wall.set("Range", (float) begin, (float) end);
		wall.set("Sea", (float) (sea - viewpoint.camera().y));
		wall.set("Turn", step * STEP);
		drawEverywhere();
		stop();
		isUp = true;
	}

	/** After that. Where the wall is still to be seen, there is nothing again. */
	void lower() {
		if (!isUp) {
			return;
		}
		isUp = false;
		start();
		GL30C.glClearBufferfv(GL11C.GL_COLOR, 0, NOWHERE);
		RenderSystem.depthMask(false);
		RenderSystem.depthFunc(GL11C.GL_EQUAL);
		wall.use();
		drawEverywhere();
		RenderSystem.depthMask(true);
		RenderSystem.colorMask(false, false, false, false);
		RenderSystem.depthFunc(GL11C.GL_ALWAYS);
		clear.use();
		clear.set("Untouched", UNIT);
		BufferTexture.show(UNIT, GL11C.GL_TEXTURE_2D, untouched);
		drawEverywhere();
		stop();
	}

	private static void drawEverywhere() {
		GL11C.glDrawArrays(GL11C.GL_TRIANGLES, 0, 3);
	}

	private void start() {
		GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, framebuffer);
		GlStateManager._viewport(0, 0, width, height);
		RenderSystem.enableDepthTest();
		RenderSystem.depthMask(true);
		RenderSystem.colorMask(true, true, true, true);
		RenderSystem.disableCull();
		RenderSystem.disableBlend();
		TerrainRenderer.bindVertexArray(empty);
	}

	private static void stop() {
		TerrainRenderer.release();
		RenderSystem.colorMask(true, true, true, true);
		RenderSystem.depthFunc(GL11C.GL_LEQUAL);
		RenderSystem.enableCull();
	}

	/** Uses this depth from now on. */
	private void fit(int depthTexture, int width, int height) {
		if (framebuffer == 0) {
			wall = wallProgram();
			clear = clearProgram();
			empty = GL45C.glCreateVertexArrays();
			framebuffer = GL45C.glCreateFramebuffers();
		}
		if (this.width != width || this.height != height) {
			this.width = width;
			this.height = height;
			GL11C.glDeleteTextures(untouched);
			untouched = GL45C.glCreateTextures(GL11C.GL_TEXTURE_2D);
			GL45C.glTextureStorage2D(untouched, 1, GL30C.GL_R8, width, height);
			GL45C.glTextureParameteri(untouched, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST);
			GL45C.glNamedFramebufferTexture(framebuffer, GL30C.GL_COLOR_ATTACHMENT0, untouched, 0);
		}
		// Another one may have got the same number
		GL45C.glNamedFramebufferTexture(framebuffer, GL30C.GL_DEPTH_ATTACHMENT, depthTexture, 0);
	}
}
