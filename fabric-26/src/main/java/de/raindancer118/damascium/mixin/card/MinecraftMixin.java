package de.raindancer118.damascium.mixin.card;

import de.raindancer118.damascium.card.TitlePicture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.TextureManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** See {@link TitlePicture}. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	@Shadow
	@Final
	public GameRenderer gameRenderer;
	@Shadow
	@Final
	private TextureManager textureManager;
	@Shadow
	public ClientLevel level;

	/** Minecraft closes what was there under the same name, and reads it in again once somebody asks for it. */
	@Inject(method = "setLevel", at = @At("TAIL"))
	private void damascium$hideTitlePicture(ClientLevel entered, CallbackInfo ci) {
		gameRenderer.registerPanoramaTextures(textureManager);
	}

	@Inject(method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;ZZ)V", at = @At("HEAD"))
	private void damascium$bringTitlePicture(Screen next, boolean keepsPacks, boolean stopsSound, CallbackInfo ci) {
		if (level != null) {
			TitlePicture.prepare((Minecraft) (Object) this);
		}
	}
}
