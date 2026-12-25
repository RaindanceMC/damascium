package de.raindancer118.damascium.engine;

import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector2f;

/**
 * Where a picture is taken from: the matrices that turn a place seen from the camera into a place on the screen, and where in the world the
 * camera is. That is the player for the picture itself and the light for the shadow map of a shader pack.
 *
 * @param shiftX how far a shader pack moves everything on the screen after that, which is 2 units wide
 * @param shiftY the same along the height
 */
record Viewpoint(Matrix4f view, Matrix4f projection, Vec3 camera, float shiftX, float shiftY) {
	Viewpoint(Matrix4f view, Matrix4f projection, Vec3 camera) {
		this(view, projection, camera, 0, 0);
	}

	/** @param shift null for none */
	Viewpoint(Matrix4f view, Matrix4f projection, Vec3 camera, Vector2f shift) {
		this(view, projection, camera, shift == null ? 0 : shift.x, shift == null ? 0 : shift.y);
	}

	/** @return one that stays the same when Minecraft goes on using the matrices for something else */
	Viewpoint copy() {
		return new Viewpoint(new Matrix4f(view), new Matrix4f(projection), camera, shiftX, shiftY);
	}

	/** @return {@code into}, which then holds projection times view, and the shift after them */
	Matrix4f viewProjection(Matrix4f into) {
		return projection.mul(view, into).translateLocal(shiftX, shiftY, 0);
	}

	/** Shaders get the camera split into whole blocks and the rest, so coordinates far away from the origin keep their precision. */
	void setCamera(Program program, String block, String offset) {
		int x = (int) Math.floor(camera.x);
		int y = (int) Math.floor(camera.y);
		int z = (int) Math.floor(camera.z);
		program.set(block, x, y, z);
		program.set(offset, (float) (camera.x - x), (float) (camera.y - y), (float) (camera.z - z));
	}
}
