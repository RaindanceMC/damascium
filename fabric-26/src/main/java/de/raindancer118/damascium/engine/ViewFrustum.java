package de.raindancer118.damascium.engine;

import java.util.Arrays;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** What the culling has to know about the view of a frame, worked out once for all layers. */
final class ViewFrustum {
	/** Far more than what rounding can do. */
	static final float MARGIN = -0.03F;

	final Matrix4f view;
	final Matrix4f projection;
	/** Projection times view. */
	final Matrix4f matrix;
	final Vec3 camera;
	/** Of the picture, in pixels. */
	final int width;
	final int height;
	/** The six planes around everything in view, seen from the camera. */
	final Vector4f[] planes = new Vector4f[6];
	/** Where all lines of sight meet, seen from the camera. */
	final Vector3f eye;

	ViewFrustum(Matrix4f view, Matrix4f projection, Vec3 camera, int width, int height) {
		this.view = new Matrix4f(view);
		this.projection = new Matrix4f(projection);
		this.camera = camera;
		this.width = width;
		this.height = height;
		matrix = projection.mul(view, new Matrix4f());
		Arrays.setAll(planes, i -> matrix.frustumPlane(i, new Vector4f()));
		eye = CameraPrecision.eye(matrix);
	}

	/** @return whether both show the very same view, down to its size */
	boolean isLike(ViewFrustum other) {
		return matrix.equals(other.matrix) && camera.equals(other.camera) && width == other.width && height == other.height;
	}

	/** @return whether the section touches the view, however far its faces reach out of it */
	boolean touches(Section section) {
		float x = (float) ((section.x << 4) - camera.x) - 8;
		float y = (float) ((section.y << 4) - camera.y) - 8;
		float z = (float) ((section.z << 4) - camera.z) - 8;
		return touches(planes, planes.length, x, y, z, x + 32, y + 32, z + 32);
	}

	/**
	 * @param count only the first so many planes matter
	 * @return whether a box reaches into the space between the planes. Now and then also for one that is just outside of a corner
	 */
	static boolean touches(Vector4f[] planes, int count, float lowX, float lowY, float lowZ, float highX, float highY, float highZ) {
		for (int i = 0; i < count; i++) {
			var plane = planes[i];
			if (plane.x * (plane.x > 0 ? highX : lowX) + plane.y * (plane.y > 0 ? highY : lowY) + plane.z * (plane.z > 0 ? highZ : lowZ)
					+ plane.w < MARGIN) {
				return false;
			}
		}
		return true;
	}
}
