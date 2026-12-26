package de.raindancer118.damascium.engine;

import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * What of far terrain matters for a map of shadows, for whole runs of {@link FarSight#runs}. The light comes from one direction, so all
 * faces of a side are turned away from it at once. The graphics card would find that out for each of them. See docs/proof/far.md, 3.
 */
public final class FarLight {
	/** As {@link #reach} if there is no limit. */
	public static final float ENDLESS = 1E9F;
	/** How much a side may be turned away and still count, for the rounding. */
	private static final float EDGE_ON = 0.001F;
	/** How many blocks a shadow may be off on the map, see docs/proof/horizon.md, 10. */
	private static final float SPARE = 16;
	/** The shader asks for whole sections, and a bit more. */
	private static final float SECTION = 18;

	/** How many blocks a section with a shadow may be away along each axis. */
	final float reach;
	private final FrustumIntersection map;
	private final Vector4f[] volume;
	/** A bit for each side that is turned towards the light. */
	private final int sides;

	/**
	 * @param view of the light, which looks along -z
	 * @param map what is on the map, counted from the camera, or null for everything
	 * @param picture projection and view of what the player sees, or null if things matter whose shadow falls beside that
	 */
	public FarLight(Matrix4f view, FrustumIntersection map, Matrix4f picture, float reach) {
		this.map = map;
		this.reach = reach;
		var light = new Vector3f(view.m02(), view.m12(), view.m22());
		volume = picture == null ? new Vector4f[0] : ShadowVolume.planes(picture, light);
		sides = towards(light.y, FarFaces.UP, FarFaces.DOWN) | towards(light.z, FarFaces.SOUTH, FarFaces.NORTH)
				| towards(light.x, FarFaces.EAST, FarFaces.WEST) | 1 << FarQuads.WHOLE;
	}

	private static int towards(float part, int side, int opposite) {
		return (part > -EDGE_ON ? 1 << side : 0) | (part < EDGE_ON ? 1 << opposite : 0);
	}

	/**
	 * @param runs of the mesh
	 * @param at where the numbers of the run begin
	 * @param x of the corner that the places of the mesh are counted from, seen from the camera
	 */
	boolean hits(int[] runs, int at, float x, float y, float z) {
		if ((runs[at + 3] >>> FarSight.SIDES & sides) == 0) {
			return false;
		}
		float lowX = x + (runs[at] & 0xFFFF);
		float lowY = y + (runs[at] >>> 16);
		float lowZ = z + (runs[at + 1] & 0xFFFF);
		float highX = x + (runs[at + 1] >>> 16);
		float highY = y + (runs[at + 2] & 0xFFFF);
		float highZ = z + (runs[at + 2] >>> 16);
		float most = reach + SECTION;
		return Math.max(lowX, Math.max(lowY, lowZ)) < most && Math.min(highX, Math.min(highY, highZ)) > -most
				&& (map == null || map.testAab(lowX, lowY, lowZ, highX, highY, highZ))
				&& ViewFrustum.touches(volume, volume.length, lowX - SPARE, lowY - SPARE, lowZ - SPARE, highX + SPARE, highY + SPARE,
						highZ + SPARE);
	}
}
