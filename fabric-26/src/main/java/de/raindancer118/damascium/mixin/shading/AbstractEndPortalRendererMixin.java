package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.shading.EndPortal;
import de.raindancer118.damascium.shading.Frame;
import java.util.Collection;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.AbstractEndPortalRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the portal of the end in a way that packs understand, see {@link EndPortal}. */
@Mixin(AbstractEndPortalRenderer.class)
abstract class AbstractEndPortalRendererMixin {
	@Inject(method = "submitCube", at = @At("HEAD"), cancellable = true)
	private static void damascium$draw(CallbackInfo ci, @Local(argsOnly = true) Collection<Direction> sides,
			@Local(argsOnly = true) PoseStack pose, @Local(argsOnly = true) SubmitNodeCollector to) {
		if (Frame.isDrawing()) {
			to.submitCustomGeometry(pose, RenderTypes.entitySolid(AbstractEndPortalRenderer.END_PORTAL_LOCATION),
					(at, buffer) -> EndPortal.draw(at, buffer, sides::contains, 0, 1, LightCoordsUtil.FULL_BRIGHT,
							OverlayTexture.NO_OVERLAY));
			ci.cancel();
		}
	}
}
