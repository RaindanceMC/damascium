package de.raindancer118.damascium.mixin.shading;

import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.shading.Frame;
import net.minecraft.client.gui.Gui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Leaves the vignette out if the pack darkens the corners itself. */
@Mixin(Gui.class)
abstract class GuiMixin {
	@Inject(method = "renderVignette", at = @At("HEAD"), cancellable = true)
	private void damascium$hideVignette(CallbackInfo ci) {
		if (Frame.hides("vignette")) {
			// The state that everything behind it relies on
			RenderSystem.enableDepthTest();
			RenderSystem.defaultBlendFunc();
			ci.cancel();
		}
	}
}
