package de.raindancer118.damascium.mixin.shading;

import de.raindancer118.damascium.shading.PackPage;
import de.raindancer118.damascium.ui.ShaderOverlay;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Offers shader packs in the settings. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	@Inject(method = "<init>", at = @At("RETURN"))
	private void damascium$offerPacks(CallbackInfo ci) {
		PackPage.open();
	}

	@Inject(method = "runTick", at = @At("HEAD"))
	private void damascium$frameStarts(boolean render, CallbackInfo ci) {
		ShaderOverlay.frameStarts();
	}
}
