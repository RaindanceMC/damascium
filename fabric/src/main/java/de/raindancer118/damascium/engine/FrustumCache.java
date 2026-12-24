package de.raindancer118.damascium.engine;

import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Whether a section is in the picture. Thousands of them wait for the workers while a world is new, and with the camera standing still each
 * frame asks for the same ones, so the answers stay as long as the picture does.
 */
final class FrustumCache {
	private final Grid grid;
	/** Per slot the number of the picture that was asked about last, and the answer in the lowest bit. */
	private final int[] sections;
	/** The same for each column as a whole. If it is outside, so are all sections in it. */
	private final int[] columns;
	private final Matrix4f picture = new Matrix4f();
	private Vec3 camera;
	/** Counts pictures in steps of two, the lowest bit is for the answer. */
	private int number;

	FrustumCache(Grid grid) {
		this.grid = grid;
		sections = new int[grid.slots()];
		columns = new int[grid.slots() / grid.height];
	}

	void begin(Vec3 camera, Matrix4f picture) {
		if (!camera.equals(this.camera) || !picture.equals(this.picture)) {
			this.camera = camera;
			this.picture.set(picture);
			number += 2;
		}
	}

	boolean contains(int slot, Frustum frustum) {
		int column = slot / grid.height;
		if ((columns[column] & ~1) != number) {
			var box = grid.box(slot);
			columns[column] = number
					| (frustum.isVisible(box.setMinY(grid.bottom << 4).setMaxY(grid.bottom + grid.height << 4)) ? 1 : 0);
		}
		if ((columns[column] & 1) == 0) {
			return false;
		}
		if ((sections[slot] & ~1) != number) {
			sections[slot] = number | (frustum.isVisible(grid.box(slot)) ? 1 : 0);
		}
		return (sections[slot] & 1) != 0;
	}
}
