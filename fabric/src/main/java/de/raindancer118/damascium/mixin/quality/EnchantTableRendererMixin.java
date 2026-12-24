package de.raindancer118.damascium.mixin.quality;

import de.raindancer118.damascium.Settings;
import net.minecraft.client.renderer.blockentity.EnchantTableRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The floating books over enchanting tables can be switched off. */
@Mixin(EnchantTableRenderer.class)
abstract class EnchantTableRendererMixin {
	@Inject(
			method = "render(Lnet/minecraft/world/level/block/entity/EnchantingTableBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V",
			at = @At("HEAD"),
			cancellable = true)
	private void damascium$leaveOut(CallbackInfo ci) {
		if (!Settings.get().enchantingBooks) {
			ci.cancel();
		}
	}
}
