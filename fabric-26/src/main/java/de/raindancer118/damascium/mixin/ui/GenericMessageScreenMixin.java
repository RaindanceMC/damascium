package de.raindancer118.damascium.mixin.ui;

import de.raindancer118.damascium.Settings;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Behind {@code WorldView} nobody would see what {@link GenericMessageScreen} puts there. */
@Mixin(GenericMessageScreen.class)
abstract class GenericMessageScreenMixin {
	@Inject(method = "extractBackground", at = @At("HEAD"), cancellable = true)
	private void damascium$noBackground(GuiGraphicsExtractor graphics, CallbackInfo ci) {
		if (Settings.get().worldScreens) {
			ci.cancel();
		}
	}
}
