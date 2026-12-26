package de.raindancer118.damascium.engine;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.nio.ByteBuffer;
import java.util.stream.Stream;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * What of far terrain a picture cannot show at all. {@code far.csh} looks at each block of faces, this leaves out whole runs of them
 * before: those beside the picture, and those with nothing but sides that are turned away. See docs/proof/far.md, 3.
 */
final class FarSight {
	/** Blocks that a group of far.csh goes over at most. */
	static final int RUN = 64;
	/**
	 * Numbers for each run, like those of a block: the corners of its box, and from bit 24 of the last one on a bit for each side. The bits
	 * below say with which block it begins.
	 */
	static final int WORDS = 4;
	private static final int SIDES = 24;

	/** As in fartest.glsl. */
	private static final float PUSH = 1 / 64F;
	private static final float EDGE_ON = 0.001F;
	private static final float MOST_OVERLAP = 1 / 64F;
	/** The shader leaves out what is 0.03 blocks beside the picture. More than that, so that rounding never decides. */
	private static final float BESIDE = 0.1F;
	private static final float ROUNDING = 0.01F;

	private final Matrix4f viewProjection = new Matrix4f();
	private final Vector4f[] planes = Stream.generate(Vector4f::new).limit(6).toArray(Vector4f[]::new);
	private final Vector4f away = new Vector4f();
	private Vector3f eye;
	private Viewpoint viewpoint;
	private float loosePerBlock;
	private float tilt;
	private float grazing;
	private float fine;

	// Of the mesh that is asked about

	private float originX;
	private float originY;
	private float originZ;
	private boolean areSheets;
	private float loose;

	/** @return the numbers of the whole mesh, and then of each run in it. A run only has blocks with the same sides */
	static int[] runs(ByteBuffer blocks) {
		int count = blocks.remaining() / FarQuads.BLOCK_BYTES;
		var runs = new IntArrayList();
		add(blocks, 0, count, runs);
		int begin = 0;
		for (int block = 1; block < count; block++) {
			if (block - begin == RUN || sides(blocks, block) != sides(blocks, block - 1)) {
				add(blocks, begin, block, runs);
				begin = block;
			}
		}
		add(blocks, begin, count, runs);
		return runs.toIntArray();
	}

	private static int number(ByteBuffer blocks, int block, int word) {
		return blocks.getInt(blocks.position() + block * FarQuads.BLOCK_BYTES + 4 * word);
	}

	private static int sides(ByteBuffer blocks, int block) {
		return number(blocks, block, 3) >>> SIDES;
	}

	private static void add(ByteBuffer blocks, int from, int to, IntArrayList runs) {
		int lowX = 0xFFFF;
		int lowY = 0xFFFF;
		int lowZ = 0xFFFF;
		int highX = 0;
		int highY = 0;
		int highZ = 0;
		int sides = 0;
		for (int block = from; block < to; block++) {
			int its = sides(blocks, block);
			if (its != 0) {
				sides |= its;
				int first = number(blocks, block, 0);
				int second = number(blocks, block, 1);
				int third = number(blocks, block, 2);
				lowX = Math.min(lowX, first & 0xFFFF);
				lowY = Math.min(lowY, first >>> 16);
				lowZ = Math.min(lowZ, second & 0xFFFF);
				highX = Math.max(highX, second >>> 16);
				highY = Math.max(highY, third & 0xFFFF);
				highZ = Math.max(highZ, third >>> 16);
			}
		}
		runs.add(lowX | lowY << 16);
		runs.add(lowZ | highX << 16);
		runs.add(highY | highZ << 16);
		runs.add(sides << SIDES | from);
	}

	/** @return with which block of its mesh a run begins */
	static int begin(int[] runs, int at) {
		return runs[at + 3] & (1 << SIDES) - 1;
	}

	/**
	 * Before the questions about a picture.
	 *
	 * @param loosePerBlock how much farther corners may move for each block that they are away
	 * @param tilt how far faces may turn, see {@link FaceTilt#of(int)}
	 * @param grazing see {@link #grazing(float, int, float)}
	 * @param fine see farGrowth in far.glsl
	 */
	void look(Viewpoint viewpoint, float loosePerBlock, float tilt, float grazing, float fine) {
		this.viewpoint = viewpoint;
		this.loosePerBlock = loosePerBlock;
		this.tilt = tilt;
		this.grazing = grazing;
		this.fine = fine;
		viewpoint.viewProjection(viewProjection);
		for (int i = 0; i < planes.length; i++) {
			viewProjection.frustumPlane(i, planes[i]);
		}
		viewProjection.getRow(3, away);
		eye = CameraPrecision.eye(viewProjection);
	}

	/**
	 * The graphics card may take the back of a face for its front if the eye is hardly behind it, because it rounds the corners. That is
	 * less than this many blocks, times the square of the distance, times the sum of one by each side. See docs/PROOF.md, lemma 51.
	 *
	 * @param snap what corners are rounded to, in pixels
	 * @param height of the picture, in pixels
	 * @param scale the second number on the diagonal of the projection
	 */
	static float grazing(float snap, int height, float scale) {
		return 1.25F * (float) Math.sqrt(2) * snap * 2 / (height * scale);
	}

	/**
	 * Before the questions about a mesh.
	 *
	 * @param x of the corner that its places are counted from, in the world
	 * @param loose how many blocks its corners may move
	 */
	void enter(int x, int y, int z, boolean areSheets, float loose) {
		var camera = viewpoint.camera();
		originX = (float) (x - camera.x);
		originY = (float) (y - camera.y);
		originZ = (float) (z - camera.z);
		this.areSheets = areSheets;
		this.loose = loose;
	}

	/** @return false if the shader would leave out each block of the run with these numbers */
	boolean mayShow(int[] runs, int at) {
		int sides = runs[at + 3] >>> SIDES;
		if (sides == 0) {
			return false;
		}
		float lowX = originX + (runs[at] & 0xFFFF);
		float lowY = originY + (runs[at] >>> 16);
		float lowZ = originZ + (runs[at + 1] & 0xFFFF);
		float highX = originX + (runs[at + 1] >>> 16);
		float highY = originY + (runs[at + 2] & 0xFFFF);
		float highZ = originZ + (runs[at + 2] >>> 16);
		float distance = Vector3f.length(farther(lowX, highX), farther(lowY, highY), farther(lowZ, highZ)) + 1;
		float reach = PUSH + distance * MOST_OVERLAP;
		float farthest = away.w + farther(away.x, lowX - reach, highX + reach) + farther(away.y, lowY - reach, highY + reach)
				+ farther(away.z, lowZ - reach, highZ + reach);
		float spare = loose + loosePerBlock * 1.03F * (Math.max(farthest, 0) + 2 * loose);
		float growth = areSheets ? 0.5F + Math.max(distance / fine - 1, 0) : 0;
		float more = reach + spare + growth;
		return isInView(lowX - more, lowY - more, lowZ - more, highX + more, highY + more, highZ + more)
				&& (areSheets || (sides & facing(lowX - more, lowY - more, lowZ - more, highX + more, highY + more, highZ + more)) != 0);
	}

	private static float farther(float one, float other) {
		return Math.max(Math.abs(one), Math.abs(other));
	}

	private static float farther(float factor, float one, float other) {
		return Math.max(factor * one, factor * other);
	}

	private boolean isInView(float lowX, float lowY, float lowZ, float highX, float highY, float highZ) {
		for (var plane : planes) {
			if (farther(plane.x, lowX, highX) + farther(plane.y, lowY, highY) + farther(plane.z, lowZ, highZ) + plane.w < -BESIDE) {
				return false;
			}
		}
		return true;
	}

	/** @return a bit for each side that the eye may see of something in the box */
	private int facing(float lowX, float lowY, float lowZ, float highX, float highY, float highZ) {
		float awayX = farther(lowX - eye.x, highX - eye.x);
		float awayY = farther(lowY - eye.y, highY - eye.y);
		float awayZ = farther(lowZ - eye.z, highZ - eye.z);
		// Nobody knows here how large the faces are, but one block is the least
		float edge = EDGE_ON + ROUNDING + 2 * grazing * (awayX * awayX + awayY * awayY + awayZ * awayZ);
		float edgeX = edge + tilt * (awayY + awayZ);
		float edgeY = edge + tilt * (awayX + awayZ);
		float edgeZ = edge + tilt * (awayX + awayY);
		return bit(FarFaces.DOWN, eye.y - edgeY < highY) | bit(FarFaces.UP, eye.y + edgeY > lowY)
				| bit(FarFaces.NORTH, eye.z - edgeZ < highZ) | bit(FarFaces.SOUTH, eye.z + edgeZ > lowZ)
				| bit(FarFaces.WEST, eye.x - edgeX < highX) | bit(FarFaces.EAST, eye.x + edgeX > lowX) | bit(FarQuads.WHOLE, true);
	}

	private static int bit(int number, boolean isSet) {
		return isSet ? 1 << number : 0;
	}
}
