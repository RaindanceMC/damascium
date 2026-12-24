package de.raindancer118.damascium.platform;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.client.ClientHooks;
import org.joml.Matrix4f;

/** What the mod loader does in between while the world is drawn. */
public final class Stages {
	/** How a block entity asks for a glowing outline, null if NeoForge is too old for that. */
	private static final MethodHandle OUTLINE = outline();

	private Stages() {}

	private static MethodHandle outline() {
		try {
			return MethodHandles.publicLookup().findVirtual(LevelRenderer.class, "requestOutlineEffect", MethodType.methodType(void.class));
		} catch (ReflectiveOperationException old) {
			return null;
		}
	}

	/** After a layer of the terrain. Mods draw their own things now and expect the state of that layer. */
	public static void drawn(RenderType layer, LevelRenderer renderer, Matrix4f view, Matrix4f projection, int ticks, Camera camera) {
		layer.setupRenderState();
		ClientHooks.dispatchRenderStage(layer, renderer, view, projection, ticks, camera, renderer.getFrustum());
		layer.clearRenderState();
	}

	/**
	 * Before a block entity is drawn.
	 * @return false to leave it out
	 */
	public static boolean shows(BlockEntity blockEntity, LevelRenderer renderer, BlockEntityRenderDispatcher dispatcher, Frustum frustum) {
		if (!ClientHooks.isBlockEntityRendererVisible(dispatcher, blockEntity, frustum)) {
			return false;
		}
		if (OUTLINE != null && renderer.shouldShowEntityOutlines()
				&& blockEntity.hasCustomOutlineRendering(Minecraft.getInstance().player)) {
			try {
				OUTLINE.invokeExact(renderer);
			} catch (Throwable impossible) {
				throw new IllegalStateException(impossible);
			}
		}
		return true;
	}
}
