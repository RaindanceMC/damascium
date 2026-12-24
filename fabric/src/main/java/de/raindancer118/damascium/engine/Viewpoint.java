package de.raindancer118.damascium.engine;

import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Where a picture is taken from: the matrices that turn a place seen from the camera into a place on the screen, and where in the world the
 * camera is. That is the player for the picture itself and the light for the shadow map of a shader pack.
 */
record Viewpoint(Matrix4f view, Matrix4f projection, Vec3 camera) {
	/** @return one that stays the same when Minecraft goes on using the matrices for something else */
	Viewpoint copy() {
		return new Viewpoint(new Matrix4f(view), new Matrix4f(projection), camera);
	}

	/** @return {@code into}, which then holds projection times view */
	Matrix4f viewProjection(Matrix4f into) {
		return projection.mul(view, into);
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
