package de.raindancer118.damascium.helpers;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import de.raindancer118.damascium.Settings;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;

/** Dropped things lie on the ground instead of floating above it. In water they float as always. */
public final class LyingItems {
	/** Of the pieces of a pile from one to the next, in thicknesses. */
	private static final float PIECE_DISTANCE = 1.5F;
	/** Minecraft takes what is thicker than that for a block. */
	private static final float FLAT = 0.0625F;
	/** Two of them on the same spot would flicker otherwise. */
	private static final float LEAST_HEIGHT = 0.001F;
	private static final int HEIGHTS = 16;
	/** Things tip over while they fall, by so many degrees for each block per tick. */
	private static final float TIPPING = 40;
	private static final float MOST_TIPPING = 70;
	/** Turns the number of an item into an angle that has nothing to do with that of the next. */
	private static final float GOLDEN_ANGLE = 137.508F;

	private LyingItems() {}

	/** What Minecraft does not note down about an item that it is going to draw. */
	public interface Lying {
		void damascium$lie(boolean lies, int id, float tipped);

		boolean damascium$lies();

		int damascium$id();

		float damascium$tipped();
	}

	/** Notes down how an item lies. */
	public static void prepare(ItemEntity item, ItemEntityRenderState state) {
		boolean lies = Settings.get().flatItems && !item.isInWater() && !item.isInLava();
		float tipped = item.onGround() ? 0 : Math.clamp((float) item.getDeltaMovement().y * TIPPING, -MOST_TIPPING, MOST_TIPPING);
		((Lying) state).damascium$lie(lies, item.getId(), tipped);
	}

	/**
	 * Puts the item where Minecraft would have let it float and turn.
	 *
	 * @param shape how large it is without that
	 */
	public static void place(PoseStack pose, ItemEntityRenderState state, AABB shape) {
		var lying = (Lying) state;
		int id = lying.damascium$id();
		float apart = (1 + Math.floorMod(id, HEIGHTS)) * LEAST_HEIGHT;
		float thickness = (float) shape.getZsize();
		if (thickness > FLAT) {
			pose.translate(0, apart - (float) shape.minY, 0);
			pose.rotate(Axis.YP, turned(id));
			return;
		}
		pose.translate(0, halfHeight(state.count, thickness) + apart, 0);
		pose.rotate(Axis.YP, turned(id));
		pose.rotate(Axis.XP, (float) Math.toRadians(90 + lying.damascium$tipped()));
		// Its middle belongs above the shadow
		pose.translate(0, (float) -(shape.minY + shape.maxY) / 2, (float) -(shape.minZ + shape.maxZ) / 2);
	}

	/** @return in radians */
	private static float turned(int id) {
		return (float) Math.toRadians(id * GOLDEN_ANGLE % 360);
	}

	/** @return how high the middle of a pile is */
	static float halfHeight(int pieces, float thickness) {
		return ((pieces - 1) * PIECE_DISTANCE + 1) * thickness / 2;
	}
}
