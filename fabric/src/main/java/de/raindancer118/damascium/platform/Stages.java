package de.raindancer118.damascium.platform;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.joml.Matrix4f;

/** What the mod loader does in between while the world is drawn. */
public final class Stages {
	private Stages() {}

	/** After a layer of the terrain. */
	public static void drawn(RenderType layer, LevelRenderer renderer, Matrix4f view, Matrix4f projection, int ticks, Camera camera) {}

	/**
	 * Before a block entity is drawn.
	 * @return false to leave it out
	 */
	public static boolean shows(BlockEntity blockEntity, LevelRenderer renderer, BlockEntityRenderDispatcher dispatcher, Frustum frustum) {
		return true;
	}
}
