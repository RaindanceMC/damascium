package de.raindancer118.damascium.engine;

import java.nio.ByteOrder;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL43C;

/**
 * What the programs of a shader pack do to the corners of the terrain, as told by the corners themselves. They may move them: leaves in the
 * wind, or everything far away down to make the world look round. The culling allows for that, and corners report before it is too little.
 * The answers arrive some frames later, nobody ever waits for the graphics card. See docs/PROOF.md, lemma 8 and 41.
 */
final class CornerFeedback implements SectionsInView.Movement {
	/** Behind those of pack.glsl. */
	private static final int BINDING = 16;
	/** By layer how far the farthest corner moved in 1/1024 blocks, then whether there was one. */
	private static final int HEAD_BYTES = 32;
	private static final int SHOWN = 16;
	private static final int REPORT_BYTES = HEAD_BYTES + FaceTilt.BYTES;
	/** The same for all that are blended. */
	private static final int LAYERS = 4;
	/** Then follows for the shader alone which quad has asked for each place. */
	private static final int BYTES = REPORT_BYTES + FaceTilt.QUADS * Integer.BYTES;

	private final CornerMovement[] movements = {new CornerMovement(), new CornerMovement(), new CornerMovement(), new CornerMovement()};
	private final FaceTilt tilt = new FaceTilt();
	/** Until the next answer. Decides which quads may ask to be written down. */
	private int turn;
	private int frame;
	private final Buffer reports = new Buffer(BYTES);
	private final ReadBack answers = new ReadBack(REPORT_BYTES);

	CornerFeedback() {
		reports.clear();
	}

	/** @param others storage blocks that the vertex shaders of the terrain have without this one */
	static boolean isPossible(int others) {
		return GL.getCapabilities().OpenGL45 && GL11C.glGetInteger(GL43C.GL_MAX_VERTEX_SHADER_STORAGE_BLOCKS) > others
				&& GL11C.glGetInteger(GL43C.GL_MAX_SHADER_STORAGE_BUFFER_BINDINGS) > BINDING;
	}

	/**
	 * Forgets what was seen, another pack comes.
	 *
	 * @param reshapes whether it makes triangles of its own behind the corners, so that anything could be visible
	 */
	void restart(boolean reshapes) {
		for (var movement : movements) {
			movement.restart(reshapes);
		}
		tilt.restart(reshapes);
	}

	private static int kind(int layer) {
		return Math.min(layer, LAYERS - 1);
	}

	@Override
	public float reach(int layer) {
		return movements[kind(layer)].allowed();
	}

	@Override
	public float tilt(int layer) {
		return tilt.of(layer);
	}

	@Override
	public float turnsWithin() {
		return Float.MAX_VALUE;
	}

	/**
	 * Before a draw: lets the corners find out how far they were moved.
	 *
	 * @param viewProjection of the picture as the pack shifts it, as far as anybody knows
	 * @param perBlock how much further than that it may shift it for each block of distance
	 */
	void ask(Program program, int layer, Matrix4f viewProjection, float perBlock) {
		reports.bindStorage(BINDING);
		program.set("damascium_Straight", withoutDepth(new Matrix4f(viewProjection)).invert());
		program.set("damascium_Reported", movements[kind(layer)].reported(), perBlock);
		program.set("damascium_Asked", kind(layer) + 1);
		program.set("damascium_Turn", turn, frame);
	}

	/** @return the matrix from a place to x, y and w of what it is multiplied to, and 1 */
	private static Matrix4f withoutDepth(Matrix4f viewProjection) {
		return viewProjection.setRow(2, viewProjection.getRow(3, new Vector4f())).setRow(3, new Vector4f(0, 0, 0, 1));
	}

	/** Once per picture, after the draws. */
	void update() {
		frame++;
		if (!answers.isAsked()) {
			answers.ask(reports);
			turn++;
			reports.clear();
			return;
		}
		var answer = answers.take();
		if (answer != null) {
			int shown = 0;
			for (int kind = 0; kind < LAYERS; kind++) {
				boolean isShown = answer.getInt(SHOWN + 4 * kind) != 0;
				movements[kind].take(answer.getInt(4 * kind) / 1024F, isShown);
				shown |= isShown ? 1 << kind : 0;
			}
			tilt.read(answer.slice(HEAD_BYTES, FaceTilt.BYTES).order(ByteOrder.nativeOrder()), shown);
		}
	}
}
