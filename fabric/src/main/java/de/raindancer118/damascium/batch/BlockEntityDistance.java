package de.raindancer118.damascium.batch;

import de.raindancer118.damascium.Settings;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

/** Which block entities are near enough to be drawn. */
public final class BlockEntityDistance {
	private BlockEntityDistance() {}

	@SuppressWarnings("unchecked")
	static boolean shows(BlockEntityRenderer<?> renderer, BlockEntity block, Vec3 camera) {
		var known = (BlockEntityRenderer<BlockEntity>) renderer;
		return known.shouldRender(block, camera) && isWithinShare(known, block, camera);
	}

	/** Beacon beams and the like are meant to be seen from afar, they stay. */
	public static <T extends BlockEntity> boolean isWithinShare(BlockEntityRenderer<T> renderer, T block, Vec3 camera) {
		int share = Settings.get().nearbyThings;
		return share >= 100 || renderer.shouldRenderOffScreen(block)
				|| Vec3.atCenterOf(block.getBlockPos()).closerThan(camera, renderer.getViewDistance() * share / 100.0);
	}
}
