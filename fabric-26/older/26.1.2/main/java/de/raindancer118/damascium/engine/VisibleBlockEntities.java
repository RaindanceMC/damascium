package de.raindancer118.damascium.engine;

import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Block entities that are drawn because their section is in view. */
public final class VisibleBlockEntities {
	private VisibleBlockEntities() {}

	/**
	 * @return null if there is nothing to draw. Beams of beacons are not in Minecraft's sections, the level has a list of them, and here
	 * they would come twice
	 */
	public static BlockEntityRenderState extract(BlockEntityRenderDispatcher dispatcher, BlockEntity block, float partialTicks,
			ModelFeatureRenderer.CrumblingOverlay cracks) {
		var renderer = dispatcher.getRenderer(block);
		return renderer == null || renderer.shouldRenderOffScreen() ? null : dispatcher.tryExtractRenderState(block, partialTicks, cracks);
	}
}
