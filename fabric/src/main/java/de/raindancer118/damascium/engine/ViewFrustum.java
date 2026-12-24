package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** What the culling has to know about the {@link Viewpoint} of the frame at hand, worked out once for all layers. */
final class ViewFrustum {
	/** Far more than what rounding can do. */
	private static final float MARGIN = -0.03F;

	/** The six planes around everything in view, seen from the camera. */
	final Vector4f[] planes = new Vector4f[6];
	/** Projection times view. */
	final Matrix4f matrix = new Matrix4f();
	/** Where all lines of sight meet, seen from the camera. */
	Vector3f eye = new Vector3f();
	private final Matrix4f next = new Matrix4f();
	private Vec3 camera = Vec3.ZERO;
	private int width;
	private int height;

	ViewFrustum() {
		for (int i = 0; i < planes.length; i++) {
			planes[i] = new Vector4f();
		}
	}

	/** @return whether the picture shows the very same view as the last one, down to its size */
	boolean update(Viewpoint viewpoint, RenderTarget target) {
		viewpoint.viewProjection(next);
		boolean isSame = next.equals(matrix) && viewpoint.camera().equals(camera) && target.width == width && target.height == height;
		matrix.set(next);
		camera = viewpoint.camera();
		width = target.width;
		height = target.height;
		for (int i = 0; i < planes.length; i++) {
			matrix.frustumPlane(i, planes[i]);
		}
		eye = CameraPrecision.eye(matrix);
		return isSame;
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
