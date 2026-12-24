package de.raindancer118.damascium.engine;

import java.util.Arrays;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * Follows the lines of sight of a single view from section to section. {@link Reach} does that for all views at once, so this one finds
 * less, but has to look again for every picture. See docs/PROOF.md, lemma 25.
 */
final class ViewReach {
	/** In blocks. The places of eye, planes and sections are off by far less. */
	private static final float MARGIN = 0.05F;
	/** Between the eye and the near plane there are lines of sight, too, so only the four sides of the view count. */
	private static final int SIDES = 4;

	private final Grid grid;
	/** Per slot the sides through which a line of sight may come in, 0 if there is none. */
	private final byte[] entered;

	ViewReach(Grid grid) {
		this.grid = grid;
		entered = new byte[grid.slots()];
	}

	/** @return true if a line of sight may pass this section in the view looked at last */
	boolean meets(int slot) {
		return entered[slot] != 0;
	}

	/**
	 * @param reach {@link Reach.Result#isIn around} the eye
	 * @param planes of the view, from the camera like the eye
	 * @return false if there is no way to tell
	 */
	boolean look(Reach.Result reach, Vector4f[] planes, Vec3 camera, Vector3f eye) {
		int start = grid.slot(reach.x(), reach.y(), reach.z());
		if (reach.way() == null || start < 0) {
			return false;
		}
		Arrays.fill(entered, (byte) 0);
		entered[start] = Reach.START;
		for (int slot : reach.way()) {
			int from = entered[slot];
			if (from == 0) {
				continue;
			}
			int column = slot / grid.height;
			int level = slot - column * grid.height;
			long place = grid.place(column);
			int sectionX = Grid.columnX(place);
			int sectionZ = Grid.columnZ(place);
			float x = (float) ((sectionX << 4) + 8 - camera.x);
			float y = (float) ((grid.bottom + level << 4) + 8 - camera.y);
			float z = (float) ((sectionZ << 4) + 8 - camera.z);
			if (!ViewFrustum.touches(planes, SIDES, x - 8, y - 8, z - 8, x + 8, y + 8, z + 8)) {
				continue;
			}
			x -= eye.x;
			y -= eye.y;
			z -= eye.z;
			int exits = Reach.pass(grid.sight(slot), from, straight(Math.abs(x), Math.abs(y), Math.abs(z)), 0) & onwards(x, y, z);
			if ((exits & 1) != 0 && level > 0) {
				entered[slot - 1] |= 1 << 1;
			}
			if ((exits & 2) != 0 && level < grid.height - 1) {
				entered[slot + 1] |= 1;
			}
			for (exits &= 0b111100; exits != 0; exits &= exits - 1) {
				int direction = Integer.numberOfTrailingZeros(exits);
				int beside = grid.beside(column, direction);
				if (grid.place(beside) == Grid.column(sectionX + Reach.DX[direction], sectionZ + Reach.DZ[direction])) {
					entered[beside * grid.height + level] |= (byte) (1 << (direction ^ 1));
				}
			}
		}
		return true;
	}

	/**
	 * Sides that lead away from the eye.
	 * @param x of the middle of a section, from the eye
	 */
	private static int onwards(float x, float y, float z) {
		float most = 8 + MARGIN;
		return (y <= most ? 1 : 0) | (y >= -most ? 2 : 0) | (z <= most ? 4 : 0) | (z >= -most ? 8 : 0) | (x <= most ? 16 : 0)
				| (x >= -most ? 32 : 0);
	}

	/** Sides that a line from the eye can leave through after it came in right across. */
	private static int straight(float x, float y, float z) {
		return (y + MARGIN >= Math.max(x, z) ? 0b11 : 0) | (z + MARGIN >= Math.max(x, y) ? 0b1100 : 0)
				| (x + MARGIN >= Math.max(y, z) ? 0b110000 : 0);
	}
}
