package de.raindancer118.damascium.mixin.quality;

import de.raindancer118.damascium.Settings;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.client.gui.components.toasts.RecipeToast;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.client.gui.components.toasts.TutorialToast;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The notes in the upper right corner can be switched off by kind. */
@Mixin(ToastComponent.class)
abstract class ToastComponentMixin {
	@Inject(method = "addToast", at = @At("HEAD"), cancellable = true)
	private void damascium$note(Toast toast, CallbackInfo ci) {
		var settings = Settings.get();
		if (!settings.advancementNotes && toast instanceof AdvancementToast || !settings.recipeNotes && toast instanceof RecipeToast
				|| !settings.systemNotes && toast instanceof SystemToast || !settings.tutorialNotes && toast instanceof TutorialToast) {
			ci.cancel();
		}
	}
}
