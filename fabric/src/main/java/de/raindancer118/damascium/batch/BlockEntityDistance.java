package de.raindancer118.damascium.batch;

import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.engine.FlywheelVisuals;
import de.raindancer118.damascium.shading.Shading;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

/** Decides which block entities are near enough to be drawn. The settings can shorten the distance that Minecraft has for each kind. */
public final class BlockEntityDistance {
	private BlockEntityDistance() {}

	@SuppressWarnings("unchecked")
	static boolean isVisible(BlockEntityRenderer<?> renderer, BlockEntity block, Vec3 camera) {
		var matching = (BlockEntityRenderer<BlockEntity>) renderer;
		return isVisible(matching, block, camera, matching.shouldRender(block, camera));
	}

	/**
	 * Beacon beams are meant to be seen from afar and stay. Flywheel shows its machines as far as the world goes. It rests while there is a
	 * shader pack, and they would disappear much closer.
	 *
	 * @param isNear whether its renderer would draw it
	 */
	public static <T extends BlockEntity> boolean isVisible(BlockEntityRenderer<T> renderer, T block, Vec3 camera, boolean isNear) {
		int percent = Settings.get().nearbyThings;
		if (isNear && (percent >= 100 || renderer.shouldRenderOffScreen(block)
				|| isWithin(block.getBlockPos(), camera, renderer.getViewDistance(), percent))) {
			return true;
		}
		return Shading.isOn() && FlywheelVisuals.knows(block)
				&& isWithin(block.getBlockPos(), camera, Minecraft.getInstance().options.getEffectiveRenderDistance() * 16, percent);
	}

	/** @param percent of the reach, which is in blocks */
	static boolean isWithin(BlockPos pos, Vec3 camera, int reach, int percent) {
		return Vec3.atCenterOf(pos).closerThan(camera, reach * percent / 100.0);
	}
}
