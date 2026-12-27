package de.raindancer118.damascium.mixin.ui;

import de.raindancer118.damascium.ui.Keys;
import de.raindancer118.damascium.ui.LastPlace;
import de.raindancer118.damascium.ui.Meter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells the classes behind our screens when a frame begins or ends, when the player leaves, and when it is time to look after the keys. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	@Shadow
	public ClientLevel level;

	@Inject(method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;ZZ)V", at = @At("HEAD"))
	private void damascium$leave(Screen next, boolean keepsPacks, boolean stopsSound, CallbackInfo ci) {
		// Packs stay when a server hands the player over to another one
		if (level != null && !keepsPacks) {
			LastPlace.onLeave();
		}
	}

	@Inject(method = "handleKeybinds", at = @At("HEAD"))
	private void damascium$keys(CallbackInfo ci) {
		Keys.handle((Minecraft) (Object) this);
	}

	@Inject(method = "renderFrame", at = @At("HEAD"))
	private void damascium$frameStarts(boolean advances, CallbackInfo ci) {
		Meter.frameStarts();
	}

	@Inject(
			method = "renderFrame",
			at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;submit()V"))
	private void damascium$frameEnds(boolean advances, CallbackInfo ci) {
		Meter.frameEnds();
	}
}
