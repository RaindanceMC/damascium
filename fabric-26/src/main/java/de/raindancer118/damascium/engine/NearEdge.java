package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.engine.GlState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL33C;
import org.lwjgl.opengl.GL43C;

/**
 * Lets the terrain nearby end at another distance for every pixel, so that no line shows where far terrain sets in. While it is drawn, the
 * depth holds a wall that nothing behind it gets through. No shader of a pack has to know about that. See docs/proof/horizon.md, 6.
 */
public final class NearEdge {
	private static final int UNIT = 0;
	private static final int BEHIND_UNIT = 1;
	private static final float[] NOWHERE = {0, 0, 0, 0};
	/** Moves the pattern to where it looks like a new one. After so many pictures it begins again. */
	private static final float STEP = 5.588238F;
	private static final int STEPS = 64;
	private static final int SLICES_BINDING = 2;
	/** Two triangles for each. */
	private static final int CORNERS = 6 * EdgeSlices.COUNT;

	private final Matrix4f toScreen = new Matrix4f();
	private final Matrix4f fromScreen = new Matrix4f();
	private Program wall;
	private Program clear;
	private Program uncover;
	private int empty;
	/** For the wall. */
	private int framebuffer;
	/** Only the depth. Nothing may be read while it could be drawn into, even if that is switched off. */
	private int depthOnly;
	private final EdgeSlices slices = new EdgeSlices();
	/** What edge.vsh reads of them. */
	private int numbers;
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
	 * @param table knows the sections
	 * @param sections the ids of those that are drawn, and maybe of others
	 */
	void raise(DrawTable table, int[] sections, int depthTexture, int width, int height, Matrix4f view, Matrix4f projection, Vec3 camera) {
		if (!isWanted) {
			return;
		}
		fit(depthTexture, width, height);
		slices.clear((float) begin, (float) (sea - camera.y));
		slices.add(table, sections, camera);
		GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, numbers);
		GL15C.glBufferData(GL43C.GL_SHADER_STORAGE_BUFFER, slices.slopes, GL15C.GL_STREAM_DRAW);
		start();
		GlState._colorMask(0);
		// What is there already may be nearer
		GlState._depthFunc(GL11C.GL_LESS);
		projection.mul(view, toScreen).invert(fromScreen);
		wall.use();
		wall.set("ToScreen", toScreen);
		wall.set("FromScreen", fromScreen);
		wall.set("ScreenSize", (float) width, (float) height);
		wall.set("Range", (float) begin, (float) end);
		wall.set("Sea", (float) (sea - camera.y));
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
		GlState._depthMask(false);
		GlState._depthFunc(GL11C.GL_EQUAL);
		wall.use();
		drawStrip();
		GlState._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, depthOnly);
		GlState._depthMask(true);
		GlState._depthFunc(GL11C.GL_ALWAYS);
		var program = behind == 0 ? clear : uncover;
		program.use();
		program.set("ToScreen", toScreen);
		program.set("Untouched", UNIT);
		if (behind != 0) {
			program.set("Behind", BEHIND_UNIT);
			show(BEHIND_UNIT, behind);
		}
		show(UNIT, untouched);
		drawStrip();
		stop();
	}

	/** Lets shaders read the texture as it is. Minecraft puts its own rules for that in front of it. */
	static void show(int unit, int texture) {
		GlState._activeTexture(GL13C.GL_TEXTURE0 + unit);
		GlState._bindTexture(texture);
		GL33C.glBindSampler(unit, 0);
	}

	private void drawStrip() {
		GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, SLICES_BINDING, numbers);
		GL11C.glDrawArrays(GL11C.GL_TRIANGLES, 0, CORNERS);
	}

	private void start() {
		GlState._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, framebuffer);
		GlState._viewport(0, 0, width, height);
		GlState._disableScissorTest();
		GlState._enableDepthTest();
		GlState._depthMask(true);
		GlState._colorMask(15);
		GlState._disableCull();
		GlState._disableBlend(0);
		GlState._glBindVertexArray(empty);
	}

	private static void stop() {
		GlState._glBindVertexArray(0);
		GlState._glUseProgram(0);
		GlState._colorMask(15);
		GlState._depthFunc(GL11C.GL_LEQUAL);
		GlState._enableCull();
	}

	/** Uses this depth from now on. */
	private void fit(int depthTexture, int width, int height) {
		if (framebuffer == 0) {
			wall = Program.draw("edge");
			clear = Program.draw("edge", "CLEAR");
			uncover = Program.draw("edge", "CLEAR", "BEHIND");
			empty = GlState._glGenVertexArrays();
			framebuffer = GlState.glGenFramebuffers();
			numbers = GL15C.glGenBuffers();
			depthOnly = GlState.glGenFramebuffers();
			GlState._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, depthOnly);
			GL11C.glDrawBuffer(GL11C.GL_NONE);
		}
		attachDepth(depthOnly, depthTexture);
		GlState._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, framebuffer);
		if (this.width != width || this.height != height) {
			this.width = width;
			this.height = height;
			if (untouched == 0) {
				untouched = GlState._genTexture();
			}
			GlState._activeTexture(GL13C.GL_TEXTURE0);
			GlState._bindTexture(untouched);
			GlState._texImage2D(GL11C.GL_TEXTURE_2D, 0, GL30C.GL_R8, width, height, 0, GL11C.GL_RED, GL11C.GL_UNSIGNED_BYTE, null);
			GlState._texParameter(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST);
			GlState._glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0, GL11C.GL_TEXTURE_2D, untouched, 0);
		}
		attachDepth(framebuffer, depthTexture);
	}

	/** Each time, because another one may have got the same number. */
	private static void attachDepth(int framebuffer, int depthTexture) {
		GlState._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, framebuffer);
		GlState._glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, GL30C.GL_DEPTH_ATTACHMENT, GL11C.GL_TEXTURE_2D, depthTexture, 0);
	}
}
