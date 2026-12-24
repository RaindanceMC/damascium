package de.raindancer118.damascium.mixin.shading;

import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.shading.Frame;
import de.raindancer118.damascium.shading.EndPortal;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.TheEndPortalRenderer;
import net.minecraft.world.level.block.entity.TheEndPortalBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the portal of the end in a way that packs understand, see {@link EndPortal}. */
@Mixin(TheEndPortalRenderer.class)
abstract class TheEndPortalRendererMixin {
	@Shadow
	protected abstract float getOffsetUp();

	@Shadow
	protected abstract float getOffsetDown();

	@Inject(
			method = "render(Lnet/minecraft/world/level/block/entity/TheEndPortalBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;"
					+ "Lnet/minecraft/client/renderer/MultiBufferSource;II)V",
			at = @At("HEAD"),
			cancellable = true)
	private void damascium$draw(TheEndPortalBlockEntity portal, float partialTick, PoseStack pose, MultiBufferSource buffers, int light,
			int overlay, CallbackInfo ci) {
		if (Frame.isDrawing()) {
			EndPortal.draw(pose, buffers, portal::shouldRenderFace, getOffsetDown(), getOffsetUp(), light, overlay);
			ci.cancel();
		}
	}
}
