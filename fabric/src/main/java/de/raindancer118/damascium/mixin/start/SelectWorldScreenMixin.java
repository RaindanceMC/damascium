package de.raindancer118.damascium.mixin.start;

import de.raindancer118.damascium.start.ClassList;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Loads the classes that a world needs while the player still picks one, see {@link ClassList}. */
@Mixin(SelectWorldScreen.class)
abstract class SelectWorldScreenMixin {
	@Inject(method = "init", at = @At("HEAD"))
	private void damascium$fetchClasses(CallbackInfo ci) {
		ClassList.fetch("join");
	}
}
