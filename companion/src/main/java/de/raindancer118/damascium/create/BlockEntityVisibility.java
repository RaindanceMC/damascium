package de.raindancer118.damascium.create;

import de.raindancer118.damascium.Damascium;
import de.raindancer118.damascium.Toggles;
import de.raindancer118.damascium.mixin.client.LevelRendererAccessor;
import net.irisshaders.iris.shadows.ShadowRenderingState;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.client.ClientHooks;

/** Whether a block entity is in the picture. Sodium draws all of them that are near enough, no matter where the camera looks. */
public final class BlockEntityVisibility {
	private BlockEntityVisibility() {}

	public static boolean visible(BlockEntity blockEntity) {
		if (!Toggles.blockEntityCulling || Damascium.IRIS && Shadows.rendering()) {
			return true;
		}
		var game = Minecraft.getInstance();
		var camera = game.gameRenderer.getMainCamera().getPosition();
		double reach = game.options.getEffectiveRenderDistance() * 16 + 64;
		var pos = blockEntity.getBlockPos();
		if (Math.abs(pos.getX() - camera.x) > reach || Math.abs(pos.getZ() - camera.z) > reach) {
			// Sable keeps its ships' blocks far outside the world and shows them somewhere else
			return true;
		}
		var levelRenderer = (LevelRendererAccessor) game.levelRenderer;
		var frustum = levelRenderer.damascium$capturedFrustum() != null ? levelRenderer.damascium$capturedFrustum()
				: levelRenderer.damascium$cullingFrustum();
		return frustum == null || ClientHooks.isBlockEntityRendererVisible(game.getBlockEntityRenderDispatcher(), blockEntity, frustum);
	}

	/** Its own class, because Iris may be missing. */
	private static final class Shadows {
		static boolean rendering() {
			return ShadowRenderingState.areShadowsCurrentlyBeingRendered();
		}
	}
}
