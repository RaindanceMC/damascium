package de.raindancer118.damascium.mixin.models;

import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.models.Subject;
import net.minecraft.client.gui.render.pip.GuiEntityRenderer;
import net.minecraft.client.renderer.state.gui.pip.GuiEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Models can look different in the inventory. */
@Mixin(GuiEntityRenderer.class)
abstract class GuiEntityRendererMixin {
	@Inject(
			method = "renderToTexture(Lnet/minecraft/client/renderer/state/gui/pip/GuiEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;)V",
			at = @At("HEAD"))
	private void damascium$tell(CallbackInfo ci, @Local(argsOnly = true) GuiEntityRenderState state) {
		((Subject) state.renderState()).damascium$setOnScreen();
	}
}
