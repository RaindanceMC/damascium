package de.raindancer118.damascium.helpers;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import de.raindancer118.damascium.Settings;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;

/** Dropped things lie on the ground instead of floating above it. In water they float as always. */
public final class LyingItems {
	/** Between the pieces of a pile, and how thick each is, in blocks before the item gets its size. */
	private static final float PIECE_DISTANCE = 0.09375F;
	private static final float PIECE_THICKNESS = 0.0625F;
	/** Two of them on the same spot would flicker otherwise. */
	private static final float LEAST_HEIGHT = 0.001F;
	private static final int HEIGHTS = 16;
	/** Things tip over while they fall, by so many degrees for each block per tick. */
	private static final float TIPPING = 40;
	private static final float MOST_TIPPING = 70;
	/** Turns the number of an item into an angle that has nothing to do with that of the next. */
	private static final float GOLDEN_ANGLE = 137.508F;

	private LyingItems() {}

	public static boolean lies(ItemEntity item) {
		return Settings.get().lyingItems && !item.isInWater() && !item.isInLava();
	}

	/** Puts the item where Minecraft would have let it float and turn. */
	public static void place(PoseStack pose, ItemEntity item, BakedModel model) {
		var shape = model.getTransforms().ground;
		var turned = Axis.YP.rotationDegrees(item.getId() * GOLDEN_ANGLE % 360);
		float apart = (1 + Math.floorMod(item.getId(), HEIGHTS)) * LEAST_HEIGHT;
		if (model.isGui3d()) {
			pose.translate(0, shape.scale.y() / 2 - shape.translation.y() + apart, 0);
			pose.mulPose(turned);
			return;
		}
		pose.translate(0, halfHeight(pieces(item.getItem()), shape.scale.z()) + apart, 0);
		pose.mulPose(turned);
		float tipped = Mth.clamp((float) item.getDeltaMovement().y * TIPPING, -MOST_TIPPING, MOST_TIPPING);
		pose.mulPose(Axis.XP.rotationDegrees(90 + (item.onGround() ? 0 : tipped)));
		// Its middle belongs above the shadow
		pose.translate(0, -shape.translation.y(), 0);
	}

	/** @return how high the middle of a pile is */
	static float halfHeight(int pieces, float scale) {
		return ((pieces - 1) * PIECE_DISTANCE + PIECE_THICKNESS) / 2 * scale;
	}

	/** Like Minecraft counts them. */
	private static int pieces(ItemStack stack) {
		int count = stack.getCount();
		return count <= 1 ? 1 : Math.min(5, 2 + (count - 1) / 16);
	}
}
