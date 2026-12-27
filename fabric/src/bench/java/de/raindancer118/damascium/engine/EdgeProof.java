package de.raindancer118.damascium.engine;

import java.nio.FloatBuffer;
import java.util.BitSet;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL42C;
import org.lwjgl.opengl.GL45C;
import org.lwjgl.system.MemoryUtil;

/**
 * The count of theorem 3 in docs/proof/horizon.md: whether terrain nearby shows anywhere beyond the place where every pixel has ended, and
 * whether some of the wall is still standing afterwards.
 */
public final class EdgeProof {
	private static final int SLICES = 128;
	/** In blocks. That far away the depth is less exact than that. */
	private static final float SPARE = 0.25F;
	/**
	 * So exactly the depth tells where the wall was. Terrain is that close to it in one of a hundred pixels, but not in four next to each
	 * other
	 */
	private static final float CLOSE = 0.1F;
	/** The depth of the game has 24 bits, what was there before has more. */
	private static final float STEP = 2F / (1 << 24);
	private static final int SHOWN = 12;

	private static FloatBuffer depth = MemoryUtil.memAllocFloat(1);
	private static FloatBuffer before = MemoryUtil.memAllocFloat(1);
	private static int sections;
	private static int texture;
	private static float sea;
	private static int looks;
	private static long beyond;
	private static long standing;
	private static int notes;

	private EdgeProof() {}

	/** @param sea how high its surface is */
	public static void raised(int sections, int texture, Object viewpoint, double sea) {
		EdgeProof.sections = sections;
		EdgeProof.texture = texture;
		EdgeProof.sea = (float) (sea - ((Viewpoint) viewpoint).camera().y);
	}

	/**
	 * After the wall has been taken away.
	 * @param behind the depth of what was there before, or 0 for nothing
	 */
	public static void lowered(Object edge, int behind, Matrix4f fromScreen, int width, int height, double begin, double end, float turn) {
		GL42C.glMemoryBarrier(GL42C.GL_ALL_BARRIER_BITS);
		depth = read(texture, depth, width * height);
		if (behind != 0) {
			before = read(behind, before, width * height);
		}
		int[] slopes = new int[2 * SLICES];
		GL45C.glGetNamedBufferSubData(((NearEdge) edge).slices.id(), 0, slopes);
		looks++;
		int found = 0;
		var isOnWall = new BitSet(width * height);
		var place = new Vector3f();
		for (int i = 0; i < width * height; i++) {
			float deep = depth.get(i);
			if (deep >= 1 || behind != 0 && Math.abs(deep - before.get(i)) < STEP) {
				continue;
			}
			fromScreen.transformProject((i % width + 0.5F) / width * 2 - 1, (i / width + 0.5F) / height * 2 - 1, deep * 2 - 1, place);
			float along = (float) Math.hypot(place.x, place.z);
			float slope = place.y / along;
			float share = share(0.06711056F * (i % width + 0.5F + turn) + 0.00583715F * (i / width + 0.5F + turn));
			isOnWall.set(i, Math.abs(along - begin - (end - begin) * share) < CLOSE);
			// What belongs to the water may lie behind it
			if (along < end + SPARE || slope * end < sea) {
				continue;
			}
			beyond++;
			if (found++ == 0 && notes < SHOWN) {
				notes++;
				double slice = Math.atan2(place.z, place.x) / (2 * Math.PI) * SLICES;
				int in = Math.floorMod((int) Math.floor(slice), SLICES);
				System.out.println(
						("DUEL beyond the edge: %d, %d is %s, %.2f blocks away and ends at %.2f, slope %.4f in slice %.3f from %.4f to %.4f, "
								+ "%d sections, sea %.3f").formatted(i % width, i / width, place, along, end, slope, slice,
										slopes[in] / 1024.0,
										slopes[SLICES + in] / 1024.0, sections, sea));
			}
		}
		for (int i = isOnWall.nextSetBit(0); i >= 0 && i < width * (height - 1); i = isOnWall.nextSetBit(i + 1)) {
			if (isOnWall.get(i + 1) && isOnWall.get(i + width) && isOnWall.get(i + width + 1)) {
				if (standing++ == 0) {
					System.out.println("DUEL still a wall at %d, %d, %d sections".formatted(i % width, i / width, sections));
				}
			}
		}
	}

	private static FloatBuffer read(int texture, FloatBuffer old, int pixels) {
		var depth = MemoryUtil.memRealloc(old, pixels).clear();
		GL45C.glGetTextureImage(texture, 0, GL11C.GL_DEPTH_COMPONENT, GL11C.GL_FLOAT, depth);
		return depth;
	}

	/** As in edge.fsh. */
	private static float share(float pixel) {
		float noise = 52.9829189F * (pixel - (float) Math.floor(pixel));
		return noise - (float) Math.floor(noise);
	}

	/** For the report, then starts over. Empty without an edge. */
	static String result() {
		if (looks == 0) {
			return "";
		}
		var text = String.format(" | beyond the edge %d pixels, still a wall in %d, looked %d times", beyond, standing, looks);
		looks = 0;
		standing = 0;
		beyond = 0;
		notes = 0;
		return text;
	}
}
