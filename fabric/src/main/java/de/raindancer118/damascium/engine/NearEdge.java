package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.Arrays;
import java.util.List;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL42C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.opengl.GL45C;

/**
 * Lets the terrain nearby end at another distance for every pixel, so that no line shows where far terrain sets in. While it is drawn, the
 * depth holds a wall that nothing behind it gets through. No shader of a pack has to know about that. See docs/proof/horizon.md, 6.
 */
public final class NearEdge {
	/** Beyond the texture units Minecraft keeps track of, and used by nobody at the same time. */
	private static final int UNIT = 15;
	private static final int BEHIND_UNIT = 14;
	private static final float[] NOWHERE = {0, 0, 0, 0};
	/** Moves the pattern to where it looks like a new one. After so many pictures it begins again. */
	private static final float STEP = 5.588238F;
	private static final int STEPS = 64;
	/** As in slices.glsl. */
	private static final int SLICES = 128;
	private static final int SLICES_BINDING = 2;
	private static final int SLICES_BYTES = 2 * SLICES * Integer.BYTES;
	/** Two triangles for each. */
	private static final int CORNERS = 6 * SLICES;
	/** Steeper than any line of sight that shows a pixel. In the steps of slices.glsl */
	private static final int STEEP = 1 << 28;

	/** Whether the wall only stands where terrain may reach it. Only the benchmark turns it off. */
	static boolean isNarrow = true;

	private final Matrix4f toScreen = new Matrix4f();
	private final Matrix4f fromScreen = new Matrix4f();
	private Program find;
	private Program wall;
	private Program clear;
	private Program uncover;
	/** Between which slopes the wall stands in each direction. */
	Buffer slices;
	/** The same for no wall at all. */
	private Buffer nowhere;
	private int empty;
	/** For the wall. */
	private int framebuffer;
	/** Only the depth. Nothing may be read while it could be drawn into, even if that is switched off. */
	private int depthOnly;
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

	private static Program findProgram() {
		return Program.compute("edge");
	}

	private static Program wallProgram() {
		return Program.draw("edge");
	}

	private static Program clearProgram() {
		return Program.draw("edge", "CLEAR");
	}

	private static Program uncoverProgram() {
		return Program.draw("edge", "CLEAR", "BEHIND");
	}

	static List<Runnable> preparation() {
		return List.of(NearEdge::findProgram, NearEdge::wallProgram, NearEdge::clearProgram, NearEdge::uncoverProgram);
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
	 * What farpack.glsl has to know so that far terrain is exactly where there is none nearby.
	 *
	 * @param cameraY how high the camera is
	 * @return where the first and where the last pixels end, how high the sea lies above the camera, and how the pattern is moved. All 0 if
	 * there is no wall in this picture
	 */
	public float[] describe(double cameraY) {
		return isWanted ? new float[] {(float) begin, (float) end, (float) (sea - cameraY), step * STEP} : NOWHERE;
	}

	/**
	 * Once per picture.
	 * @param isShaken whether the pack adds up several pictures, so that the pattern should be another one each time
	 */
	void beginPicture(boolean isShaken) {
		step = isShaken ? (step + 1) % STEPS : 0;
	}

	/**
	 * Before terrain nearby is drawn into this depth.
	 *
	 * @param sections how many are drawn. What cull.csh reads about them is bound as it is for that
	 */
	void raise(int sections, int depthTexture, int width, int height, Viewpoint viewpoint) {
		if (!isWanted || sections == 0) {
			return;
		}
		fit(depthTexture, width, height);
		findSlices(sections, viewpoint);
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
		drawStrip();
		stop();
		isUp = true;
	}

	/**
	 * After that. Where the wall is still to be seen, there is again what was there before.
	 * @param behind a texture that has its depth, or 0 for nothing. In there, 0 is nothing as well
	 */
	void lower(int behind) {
		if (!isUp) {
			return;
		}
		isUp = false;
		start();
		GL30C.glClearBufferfv(GL11C.GL_COLOR, 0, NOWHERE);
		RenderSystem.depthMask(false);
		RenderSystem.depthFunc(GL11C.GL_EQUAL);
		wall.use();
		drawStrip();
		draw(depthOnly);
		RenderSystem.depthMask(true);
		RenderSystem.depthFunc(GL11C.GL_ALWAYS);
		var program = behind == 0 ? clear : uncover;
		program.use();
		program.set("ToScreen", toScreen);
		program.set("Untouched", UNIT);
		BufferTexture.show(UNIT, GL11C.GL_TEXTURE_2D, untouched);
		if (behind != 0) {
			program.set("Behind", BEHIND_UNIT);
			BufferTexture.show(BEHIND_UNIT, GL11C.GL_TEXTURE_2D, behind);
		}
		drawStrip();
		stop();
	}

	/** Works out where any of the sections may reach the wall. Everywhere else it would be in nobody's way. */
	private void findSlices(int sections, Viewpoint viewpoint) {
		if (!isNarrow) {
			slices.write(slopes(-STEEP, STEEP));
			return;
		}
		// Clearing would make NVIDIA's driver finish all it has first
		nowhere.copyTo(slices, SLICES_BYTES);
		find.use();
		find.set("Total", sections);
		viewpoint.setCamera(find, "CameraBlock", "CameraOffset");
		find.set("Begin", (float) begin);
		find.set("Sea", (float) (sea - viewpoint.camera().y));
		slices.bindStorage(SLICES_BINDING);
		GL43C.glDispatchCompute((sections + 63) / 64, 1, 1);
		GL42C.glMemoryBarrier(GL43C.GL_SHADER_STORAGE_BARRIER_BIT | GL42C.GL_BUFFER_UPDATE_BARRIER_BIT);
	}

	private static int[] slopes(int lowest, int highest) {
		int[] slopes = new int[2 * SLICES];
		Arrays.fill(slopes, 0, SLICES, lowest);
		Arrays.fill(slopes, SLICES, 2 * SLICES, highest);
		return slopes;
	}

	private void drawStrip() {
		slices.bindStorage(SLICES_BINDING);
		GL11C.glDrawArrays(GL11C.GL_TRIANGLES, 0, CORNERS);
	}

	private void start() {
		draw(framebuffer);
		GlStateManager._viewport(0, 0, width, height);
		RenderSystem.enableDepthTest();
		RenderSystem.depthMask(true);
		RenderSystem.colorMask(true, true, true, true);
		RenderSystem.disableCull();
		RenderSystem.disableBlend();
		TerrainRenderer.bindVertexArray(empty);
	}

	private static void draw(int into) {
		GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, into);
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
			find = findProgram();
			wall = wallProgram();
			clear = clearProgram();
			uncover = uncoverProgram();
			slices = new Buffer(SLICES_BYTES);
			nowhere = new Buffer(SLICES_BYTES);
			nowhere.write(slopes(Integer.MAX_VALUE, Integer.MIN_VALUE));
			empty = GL45C.glCreateVertexArrays();
			framebuffer = GL45C.glCreateFramebuffers();
			depthOnly = GL45C.glCreateFramebuffers();
			GL45C.glNamedFramebufferDrawBuffer(depthOnly, GL11C.GL_NONE);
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
		GL45C.glNamedFramebufferTexture(depthOnly, GL30C.GL_DEPTH_ATTACHMENT, depthTexture, 0);
	}
}
