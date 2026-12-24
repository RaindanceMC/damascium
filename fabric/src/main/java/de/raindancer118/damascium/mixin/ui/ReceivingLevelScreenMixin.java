package de.raindancer118.damascium.mixin.ui;

import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.ui.WorldView;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.resources.language.I18n;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws {@link WorldView} instead of {@link ReceivingLevelScreen}, so the way into a world does not end with another screen. */
@Mixin(ReceivingLevelScreen.class)
abstract class ReceivingLevelScreenMixin {
	@Shadow
	@Final
	private ReceivingLevelScreen.Reason reason;

	/** Portals keep their own picture. */
	@Inject(method = "render", at = @At("HEAD"), cancellable = true)
	private void damascium$render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
		if (Settings.get().worldScreens && reason == ReceivingLevelScreen.Reason.OTHER) {
			WorldView.draw(graphics, I18n.get("multiplayer.downloadingTerrain"));
			ci.cancel();
		}
	}
}
