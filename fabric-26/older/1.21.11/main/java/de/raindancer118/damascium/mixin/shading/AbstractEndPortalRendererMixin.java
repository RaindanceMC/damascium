package de.raindancer118.damascium.mixin.shading;

import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.shading.EndPortal;
import de.raindancer118.damascium.shading.Frame;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.AbstractEndPortalRenderer;
import net.minecraft.client.renderer.blockentity.state.EndPortalRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the portal of the end in a way that packs understand, see {@link EndPortal}. */
@Mixin(AbstractEndPortalRenderer.class)
abstract class AbstractEndPortalRendererMixin {
	@Shadow
	protected abstract float getOffsetUp();

	@Shadow
	protected abstract float getOffsetDown();

	@Inject(
			method = "submit(Lnet/minecraft/client/renderer/blockentity/state/EndPortalRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V",
			at = @At("HEAD"),
			cancellable = true)
	private void damascium$draw(EndPortalRenderState portal, PoseStack pose, SubmitNodeCollector to, CameraRenderState camera,
			CallbackInfo ci) {
		if (Frame.isDrawing()) {
			to.submitCustomGeometry(pose, RenderTypes.entitySolid(AbstractEndPortalRenderer.END_PORTAL_LOCATION),
					(at, buffer) -> EndPortal.draw(at, buffer, portal.facesToShow::contains, getOffsetDown(), getOffsetUp(),
							LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY));
			ci.cancel();
		}
	}
}
