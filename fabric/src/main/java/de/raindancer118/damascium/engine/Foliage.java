package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.Preset;

/**
 * In which columns leaves are drawn without their holes, or meadows without their grass. Trees far away hide a lot more then, and nobody
 * sees the holes anyway. Close columns are built exactly like Minecraft's.
 */
final class Foliage {
	/** Chunks between losing the holes and getting them back, so nothing is built again and again on the border. */
	private static final int SLACK = 2;

	interface Changed {
		void column(int x, int z, boolean filled);
	}

	private final Grid grid;
	private final boolean[] filled;
	private boolean any;

	Foliage(Grid grid) {
		this.grid = grid;
		filled = new boolean[grid.width * grid.width];
	}

	boolean isFilled(int x, int z) {
		int slot = any ? grid.slot(x, grid.bottom, z) : -1;
		return slot >= 0 && filled[slot / grid.height];
	}

	/** @param holesWithin how many chunks around the camera keep the holes */
	void look(int cameraX, int cameraZ, int holesWithin, Changed changed) {
		if (holesWithin >= Preset.EVERYWHERE && !any) {
			return;
		}
		any = holesWithin < Preset.EVERYWHERE;
		int reach = grid.width / 2;
		for (int z = -reach; z <= reach; z++) {
			for (int x = -reach; x <= reach; x++) {
				int column = grid.slot(cameraX + x, grid.bottom, cameraZ + z) / grid.height;
				int within = holesWithin == 0 || filled[column] ? holesWithin : holesWithin + SLACK;
				boolean far = any && x * x + z * z >= within * within;
				if (far != filled[column]) {
					filled[column] = far;
					changed.column(cameraX + x, cameraZ + z, far);
				}
			}
		}
	}
}
