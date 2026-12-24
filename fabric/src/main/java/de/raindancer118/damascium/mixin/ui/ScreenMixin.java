package de.raindancer118.damascium.mixin.ui;

import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.ui.WorldView;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The short messages on the way into and out of a world do not draw themselves, their base class does. */
@Mixin(Screen.class)
abstract class ScreenMixin {
	@Inject(method = "render", at = @At("HEAD"), cancellable = true)
	private void damascium$render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
		if ((Object) this instanceof GenericMessageScreen message && Settings.get().worldScreens) {
			WorldView.clearChunks();
			WorldView.draw(graphics, message.getTitle().getString());
			ci.cancel();
		}
	}
}
