package de.raindancer118.damascium.mixin.shading;

import de.raindancer118.damascium.ui.ShaderOverlay;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.client.gui.screens.Overlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Loads the shader pack behind Minecraft's own loading screen. */
@Mixin(Gui.class)
abstract class GuiMixin {
	@Shadow
	private Overlay overlay;

	@ModifyVariable(method = "setOverlay", at = @At("HEAD"), argsOnly = true)
	private Overlay damascium$prepareShaders(Overlay next) {
		return next == null && overlay instanceof LoadingOverlay ? ShaderOverlay.next() : next;
	}
}
