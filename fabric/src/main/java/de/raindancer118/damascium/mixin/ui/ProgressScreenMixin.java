package de.raindancer118.damascium.mixin.ui;

import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.ui.WorldView;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Stands empty for a moment on the way into a world. Without this it flashes up between two of our screens. */
@Mixin(ProgressScreen.class)
abstract class ProgressScreenMixin {
	@Shadow
	private Component header;
	@Shadow
	private boolean stop;

	@Inject(method = "render", at = @At("HEAD"), cancellable = true)
	private void damascium$render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
		if (Settings.get().worldScreens && !stop && header == null) {
			WorldView.drawAgain(graphics);
			ci.cancel();
		}
	}
}
