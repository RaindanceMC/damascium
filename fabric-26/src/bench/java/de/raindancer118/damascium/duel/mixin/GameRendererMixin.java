package de.raindancer118.damascium.duel.mixin;

import de.raindancer118.damascium.duel.Depths;
import de.raindancer118.damascium.duel.Duel;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells {@link Depths} when the world is drawn. */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
	/** Up to 26.2 it is the first of these methods that clears the depth for the hand, then the second one. */
	@Inject(
			method = {"renderLevel", "render3dHud"},
			at = @At(
					value = "INVOKE",
					target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;clearDepthTexture(Lcom/mojang/renderpearl/api/textures/GpuTexture;D)V"))
	private void duel$keepDepth(CallbackInfo ci) {
		if (Duel.isProving()) {
			Depths.keep();
		}
	}
}
