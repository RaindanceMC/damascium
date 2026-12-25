package de.raindancer118.damascium.shading;

import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Lets a map of the shadows serve for several pictures, if the pack allows that. The sun moves slowly, so all that changes from one picture
 * to the next is where the camera stands, and that can be calculated.
 */
final class KeptShadow {
	/** With only few pictures a second, everybody would see the shadows of moving things jump. */
	private static final long LONGEST_NANOS = 30_000_000;
	/** Walking this far moves what is on the map too much, in blocks. */
	private static final double FARTHEST = 2;
	/** The cosine of the angle by which the light may turn. */
	private static final float LEAST_TURN = 0.999995F;

	private final int pictures;
	private int age;
	private long drawnAt;
	/** What the map was drawn with, null before the first one. */
	private Matrix4f view;
	private Vec3 camera;
	private boolean isFresh = true;

	/** @param pictures how many of them a map may serve at most */
	KeptShadow(int pictures) {
		this.pictures = pictures;
	}

	/** Whether this picture needs a new map. */
	boolean isFresh() {
		return isFresh;
	}

	/**
	 * Begins the next picture.
	 *
	 * @param wanted from where the light looks at the world now
	 * @param at where the camera is
	 * @return from where the light looks at what will be on the map, which is either the new or the old one
	 */
	Matrix4f next(Matrix4f wanted, Vec3 at, long now) {
		age++;
		isFresh = view == null || age >= pictures || now - drawnAt > LONGEST_NANOS || at.distanceToSqr(camera) > FARTHEST * FARTHEST
				|| hasTurned(wanted);
		if (!isFresh) {
			// A place was counted from the old camera when the map was drawn, now it is counted from the new one
			return new Matrix4f(view).translate((float) (at.x - camera.x), (float) (at.y - camera.y), (float) (at.z - camera.z));
		}
		age = 0;
		drawnAt = now;
		view = new Matrix4f(wanted);
		camera = at;
		return wanted;
	}

	private boolean hasTurned(Matrix4f wanted) {
		return view.m02() * wanted.m02() + view.m12() * wanted.m12() + view.m22() * wanted.m22() < LEAST_TURN;
	}
}
