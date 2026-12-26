package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.platform.GlStateManager;
import java.nio.ByteBuffer;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL43C;

/**
 * Finds out whether a shader pack draws far terrain wherever {@link NearEdge} lets the terrain nearby end. Many only begin with it at the
 * render distance, and where the terrain nearby ends before that there would be nothing at all. It looks at pictures without the ring and
 * counts where both kinds of terrain are at the same place. See docs/proof/horizon.md, 6.
 */
public final class RingCheck {
	enum Verdict {
		UNKNOWN, FILLED, OPEN
	}

	/** So many pixels of the ring say something about all of them. */
	static final int ENOUGH = 400;
	/** Of those that have to show far terrain. Leaves and the steps of a hill may differ. */
	private static final double PART = 0.75;
	/** Pictures between two looks that find too little of the ring. */
	private static final int PAUSE = 10;
	/** As in ringcheck.csh. Those below 9 belong to the packs. */
	private static final int BINDING = 9;
	private static final int BYTES = 4 * Integer.BYTES;
	/** Every so many columns, and all of their pixels. From low above the ground the ring is only a few pixels high. */
	private static final int COLUMNS = 8;
	private static final int GROUP = 16;
	/** Those of {@link NearEdge}, which is long done by then. */
	private static final int NEAR_UNIT = 15;
	private static final int FAR_UNIT = 14;

	private final Matrix4f fromNear = new Matrix4f();
	private final Matrix4f fromFar = new Matrix4f();
	private Program count;
	private Buffer counts;
	private ReadBack answers;
	private Verdict verdict = Verdict.UNKNOWN;
	private double begin;
	private double end;
	private double sea;
	/** Whether somebody wants to know it in this picture. */
	private boolean isAsked;
	private boolean wantsHidden;
	/** Whether the picture of the answer on its way had that. */
	private boolean hadHidden;
	private int pause;

	static Program program() {
		return Program.compute("ringcheck");
	}

	/**
	 * Before each picture that could have a ring.
	 *
	 * @param begin how many blocks away from the camera the first pixels end
	 * @param end and the last ones
	 * @param sea how high the surface of all oceans is
	 * @return whether far terrain is known to be there in all of it
	 */
	public boolean isFilled(double begin, double end, double sea) {
		if (this.begin != begin || this.end != end) {
			restart();
			this.begin = begin;
			this.end = end;
		}
		this.sea = sea;
		isAsked = true;
		return verdict == Verdict.FILLED;
	}

	/** The pack draws something else from now on. */
	public void restart() {
		verdict = Verdict.UNKNOWN;
		wantsHidden = false;
		hadHidden = false;
		pause = 0;
	}

	/** Whether this picture needs far terrain even where terrain nearby hides it. */
	public boolean wantsHidden() {
		return wantsHidden;
	}

	/**
	 * Behind the world, before the hand.
	 *
	 * @param near the depth of the terrain nearby
	 * @param far that of far terrain
	 * @param cameraY how high the camera is
	 */
	public void look(int near, Matrix4f nearProjection, int far, Matrix4f farProjection, Matrix4f view, double cameraY, int width,
			int height) {
		if (!isAsked || verdict != Verdict.UNKNOWN) {
			return;
		}
		isAsked = false;
		if (answers != null && answers.isAsked()) {
			var answer = answers.take();
			if (answer != null) {
				read(answer);
			}
			return;
		}
		if (!wantsHidden && --pause > 0) {
			return;
		}
		if (count == null) {
			count = program();
			counts = new Buffer(BYTES);
			answers = new ReadBack(BYTES);
		}
		counts.clear();
		count.use();
		nearProjection.mul(view, fromNear).invert();
		farProjection.mul(view, fromFar).invert();
		count.set("FromNear", fromNear);
		count.set("FromFar", fromFar);
		count.set("Ring", (float) begin, (float) end);
		count.set("Sea", (float) (sea - cameraY));
		count.set("Near", NEAR_UNIT);
		count.set("Far", FAR_UNIT);
		BufferTexture.show(NEAR_UNIT, GL11C.GL_TEXTURE_2D, near);
		BufferTexture.show(FAR_UNIT, GL11C.GL_TEXTURE_2D, far);
		counts.bindStorage(BINDING);
		GL43C.glDispatchCompute(groups(width / COLUMNS), groups(height), 1);
		GlStateManager._glUseProgram(0);
		answers.ask(counts);
		hadHidden = wantsHidden;
		wantsHidden = false;
	}

	private static int groups(int size) {
		return (size + GROUP - 1) / GROUP;
	}

	private void read(ByteBuffer answer) {
		int land = answer.getInt(0);
		int water = answer.getInt(8);
		if (hadHidden) {
			verdict = judge(land, answer.getInt(4), water, answer.getInt(12));
		} else {
			wantsHidden = Math.max(land, water) >= ENOUGH;
		}
		pause = PAUSE;
	}

	/**
	 * @param land how many pixels show terrain nearby in the ring
	 * @param filledLand how many of those have far terrain at the same place
	 * @param water the same for the surface of the sea
	 */
	static Verdict judge(int land, int filledLand, int water, int filledWater) {
		boolean isLandKnown = land >= ENOUGH;
		boolean isWaterKnown = water >= ENOUGH;
		if (isLandKnown && filledLand < PART * land || isWaterKnown && filledWater < PART * water) {
			return Verdict.OPEN;
		}
		return isLandKnown || isWaterKnown ? Verdict.FILLED : Verdict.UNKNOWN;
	}

	public void delete() {
		if (counts != null) {
			counts.delete();
			answers.delete();
		}
	}
}
