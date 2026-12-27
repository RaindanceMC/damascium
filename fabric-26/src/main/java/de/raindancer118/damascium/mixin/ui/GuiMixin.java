package de.raindancer118.damascium.mixin.ui;

import de.raindancer118.damascium.ui.LastPlace;
import de.raindancer118.damascium.ui.SettingsScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Puts our screens in place of those of {@link Gui}, and tells the last place when a pause begins. */
@Mixin(Gui.class)
abstract class GuiMixin {
	@Shadow
	private Screen screen;

	@ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
	private Screen damascium$ownSettings(Screen next) {
		if (next instanceof PauseScreen && Minecraft.getInstance().level != null) {
			LastPlace.onPause();
		}
		return next instanceof VideoSettingsScreen ? new SettingsScreen(screen) : next;
	}
}
