package de.raindancer118.damascium.helpers;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import de.raindancer118.damascium.Settings;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Direction;

/** Bends capes like cloth, each row of pixels hangs from the one above it. */
public final class Capes {
	private static final int WIDTH = 10;
	private static final int ROWS = 16;
	private static final int TEXTURE_WIDTH = 64;
	private static final int TEXTURE_HEIGHT = 32;
	/** Of the angle that Minecraft has for the whole cape, so much is missing at its top and added at its lower edge. */
	private static final float BEND = 0.6F;
	/** Degrees between two rows when nothing moves, and how many more there are when the cape stands out straight. */
	private static final float CALM = 0.5F;
	private static final float WILD = 2.5F;
	private static final float TICKS_PER_WAVE = 32;
	private static final float ROWS_PER_WAVE = 12;

	/** From the top to the lower edge, each is the child of the one before. */
	private static final ModelPart[] CLOTH = weave();
	/** What Minecraft has worked out for the next cape, in degrees. */
	private static float lifted;
	private static float time;

	private Capes() {}

	private static ModelPart[] weave() {
		var cloth = new ModelPart[ROWS];
		for (int row = ROWS - 1; row >= 0; row--) {
			var sides = EnumSet.of(Direction.WEST, Direction.EAST, Direction.NORTH, Direction.SOUTH);
			if (row == 0) {
				// The upper edge, y counts downwards
				sides.add(Direction.DOWN);
			}
			var cubes = new ArrayList<>(List.of(cube(row, sides)));
			if (row == ROWS - 1) {
				cubes.add(cube(0, Set.of(Direction.UP)));
			}
			cloth[row] = new ModelPart(cubes, row == ROWS - 1 ? Map.of() : Map.of("next", cloth[row + 1]));
			cloth[row].y = row == 0 ? 0 : 1;
		}
		return cloth;
	}

	/** @param row of the texture, the place is the same for all */
	private static ModelPart.Cube cube(int row, Set<Direction> sides) {
		return new ModelPart.Cube(0, row, -WIDTH / 2F, 0, -1, WIDTH, 1, 1, 0, 0, 0, false, TEXTURE_WIDTH, TEXTURE_HEIGHT, sides);
	}

	/** @param degrees how far the cape is lifted */
	public static void lift(float degrees, float ticks) {
		lifted = degrees;
		time = ticks;
	}

	/** @return whether the cape is drawn, otherwise Minecraft should do it */
	public static boolean draw(PoseStack pose, VertexConsumer to, int light, int overlay) {
		if (!Settings.get().bendingCapes) {
			return false;
		}
		for (int row = 0; row < ROWS; row++) {
			CLOTH[row].xRot = (float) -Math.toRadians(turn(row, lifted, time));
		}
		CLOTH[0].render(pose, to, light, overlay);
		return true;
	}

	/** @return by how many degrees a row is lifted more than the one above it, for the first more than all of it was */
	static float turn(int row, float lifted, float time) {
		float bend = row == 0 ? -BEND * lifted : 2 * BEND * lifted / (ROWS - 1);
		float strength = CALM + WILD * Math.min(1, Math.abs(lifted) / 90);
		// The top is sewn to the shoulders
		float loose = (float) row / ROWS;
		return bend + loose * strength * (float) Math.sin(2 * Math.PI * (time / TICKS_PER_WAVE - row / ROWS_PER_WAVE));
	}
}
