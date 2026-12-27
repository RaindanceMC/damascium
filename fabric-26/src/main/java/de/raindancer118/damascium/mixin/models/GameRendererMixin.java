package de.raindancer118.damascium.mixin.models;

import de.raindancer118.damascium.models.PackModels;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells expressions that a new frame begins. They can ask for its number and for the time since the last one. */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
	@Inject(method = "extract", at = @At("HEAD"))
	private void damascium$begin(CallbackInfo ci) {
		if (PackModels.active) {
			PackModels.begin(Minecraft.getInstance());
		}
	}
}
