package de.raindancer118.damascium.mixin.ui;

import de.raindancer118.damascium.ui.Keys;
import de.raindancer118.damascium.ui.LastPlace;
import de.raindancer118.damascium.ui.Meter;
import de.raindancer118.damascium.ui.SettingsScreen;
import de.raindancer118.damascium.ui.ShaderOverlay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.client.gui.screens.Overlay;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Puts our screens in place of those of {@link Minecraft}, and tells the classes behind them when a frame, a pause or a world begins or
 * ends.
 */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	@Shadow
	public Screen screen;
	@Shadow
	public ClientLevel level;
	@Shadow
	private Overlay overlay;

	@ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
	private Screen damascium$ownSettings(Screen next) {
		if (next instanceof PauseScreen && level != null) {
			LastPlace.onPause();
		}
		return next instanceof VideoSettingsScreen ? new SettingsScreen(screen) : next;
	}

	@ModifyVariable(method = "setOverlay", at = @At("HEAD"), argsOnly = true)
	private Overlay damascium$prepareShaders(Overlay next) {
		return next == null && overlay instanceof LoadingOverlay ? ShaderOverlay.next() : next;
	}

	@Inject(method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;Z)V", at = @At("HEAD"))
	private void damascium$leave(Screen next, boolean transfer, CallbackInfo ci) {
		if (level != null && !transfer) {
			LastPlace.onLeave();
		}
	}

	@Inject(method = "handleKeybinds", at = @At("HEAD"))
	private void damascium$keys(CallbackInfo ci) {
		Keys.handle((Minecraft) (Object) this);
	}

	@Inject(method = "runTick", at = @At("HEAD"))
	private void damascium$frameStarts(boolean render, CallbackInfo ci) {
		ShaderOverlay.frameStarts();
		Meter.frameStarts();
	}

	@Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/Window;updateDisplay()V"))
	private void damascium$frameEnds(boolean render, CallbackInfo ci) {
		Meter.frameEnds();
	}
}
