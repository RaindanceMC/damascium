package de.raindancer118.damascium.batch;

import de.raindancer118.damascium.Settings;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

/** Decides which block entities are near enough to be drawn. The settings can shorten the distance that Minecraft has for each kind. */
public final class BlockEntityDistance {
	private BlockEntityDistance() {}

	@SuppressWarnings("unchecked")
	static boolean isVisible(BlockEntityRenderer<?> renderer, BlockEntity block, Vec3 camera) {
		var matching = (BlockEntityRenderer<BlockEntity>) renderer;
		return matching.shouldRender(block, camera) && isWithinShare(matching, block, camera);
	}

	/**
	 * @return whether it is within the share of the distance that the player has set. Beacon beams are meant to be seen from afar and stay.
	 */
	public static <T extends BlockEntity> boolean isWithinShare(BlockEntityRenderer<T> renderer, T block, Vec3 camera) {
		int percent = Settings.get().nearbyThings;
		return percent >= 100 || renderer.shouldRenderOffScreen(block)
				|| Vec3.atCenterOf(block.getBlockPos()).closerThan(camera, renderer.getViewDistance() * percent / 100.0);
	}
}
